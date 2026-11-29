-- Platform administration (#15): offices can be deactivated and carry a plan with quotas; speech-to-text use is
-- metered per month. Cross-office reads go
-- through narrow SECURITY DEFINER functions that return office metadata and counts only, never customer data.
-- The operator (SUPER_ADMIN) is a separate account in the founding office, hidden from that office's admins.

alter table tenants
    add column active          boolean not null default true,
    add column plan            text    not null default 'STANDARD' check (plan in ('TRIAL', 'STANDARD', 'PRO')),
    -- null = unlimited
    add column max_users       int check (max_users > 0),
    add column max_storage_mb  int check (max_storage_mb > 0),
    add column max_stt_minutes int check (max_stt_minutes >= 0);

create table stt_usage (
    tenant_id  uuid        not null references tenants (id),
    month      date        not null check (extract(day from month) = 1),
    seconds    bigint      not null default 0 check (seconds >= 0),
    updated_at timestamptz not null default now(),
    primary key (tenant_id, month)
);

alter table stt_usage enable row level security;
alter table stt_usage force row level security;
create policy tenant_isolation on stt_usage
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update on stt_usage to estate_app;

-- A deactivated office cannot log in: login reports such users as inactive.
create or replace function auth_find_login(p_email text)
    returns table (user_id uuid, tenant_id uuid, password_hash text, active boolean)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select u.id, u.tenant_id, u.password_hash, u.active and t.active
    from users u join tenants t on t.id = u.tenant_id
    where u.email = lower(p_email)
$$;

-- Office list for the platform operator: metadata and counts, nothing an office wrote.
create function platform_tenants()
    returns table (id uuid, name text, active boolean, plan text, max_users int, max_storage_mb int,
                   max_stt_minutes int, created_at timestamptz, active_users bigint, stt_seconds_this_month bigint)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select t.id, t.name, t.active, t.plan, t.max_users, t.max_storage_mb, t.max_stt_minutes, t.created_at,
           (select count(*) from users u where u.tenant_id = t.id and u.active),
           coalesce((select s.seconds from stt_usage s
                     where s.tenant_id = t.id
                       and s.month = date_trunc('month', now() at time zone 'Europe/Istanbul')::date), 0)
    from tenants t
    order by t.created_at
$$;

revoke all on function platform_tenants() from public;
grant execute on function platform_tenants() to estate_app;

-- Start-up: the platform operator account (ADR-0006: a separate SUPER_ADMIN, hidden from office admins) is created
-- in the founding office when configured and missing.
create function app_founding_tenant() returns uuid
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select id from tenants order by created_at limit 1 $$;

create function app_has_platform_admin() returns boolean
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select exists (select 1 from users where role = 'SUPER_ADMIN') $$;

revoke all on function app_founding_tenant(), app_has_platform_admin() from public;
grant execute on function app_founding_tenant(), app_has_platform_admin() to estate_app;
