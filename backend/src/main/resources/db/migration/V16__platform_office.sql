-- The platform operator gets an office of its own (#15 review): it must not live in a customer office, where it
-- would see and change that office's business data unnoticed (ADR-0006). The platform office holds only the
-- operator account and is not listed among the offices.

alter table tenants add column platform boolean not null default false;
create unique index tenants_single_platform_uq on tenants (platform) where platform;

-- Operator accounts created by V15's bootstrap inside a customer office are removed; start-up recreates the
-- operator in the platform office from APP_BOOTSTRAP_PLATFORM_ADMIN_*.
delete from refresh_tokens
where user_id in (select u.id from users u join tenants t on t.id = u.tenant_id
                  where u.role = 'SUPER_ADMIN' and not t.platform);
delete from users u using tenants t
where t.id = u.tenant_id and u.role = 'SUPER_ADMIN' and not t.platform;

drop function app_founding_tenant();

create function app_platform_tenant() returns uuid
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select id from tenants where platform $$;

revoke all on function app_platform_tenant() from public;
grant execute on function app_platform_tenant() to estate_app;

-- Customer offices only.
create or replace function platform_tenants()
    returns table (id uuid, name text, active boolean, plan text, max_users int, max_storage_mb int,
                   max_stt_minutes int, created_at timestamptz, active_users bigint, stt_seconds_this_month bigint)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select t.id, t.name, t.active, t.plan, t.max_users, t.max_storage_mb, t.max_stt_minutes, t.created_at,
           (select count(*) from users u where u.tenant_id = t.id and u.active and u.role <> 'SUPER_ADMIN'),
           coalesce((select s.seconds from stt_usage s
                     where s.tenant_id = t.id
                       and s.month = date_trunc('month', now() at time zone 'Europe/Istanbul')::date), 0)
    from tenants t
    where not t.platform
    order by t.created_at
$$;

-- The first customer office is still bootstrapped when only the platform office exists.
create or replace function app_has_any_tenant() returns boolean
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select exists (select 1 from tenants where not platform) $$;
