-- Offices (tenants), their users and refresh tokens (ADR-0006).

create table tenants (
    id         uuid primary key,
    name       text        not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

alter table tenants enable row level security;
alter table tenants force row level security;
create policy tenant_isolation on tenants
    using (id = app_current_tenant())
    with check (id = app_current_tenant());

create table users (
    id            uuid primary key,
    tenant_id     uuid        not null references tenants (id),
    email         text        not null,
    password_hash text        not null,
    full_name     text        not null,
    role          text        not null check (role in ('SUPER_ADMIN', 'TENANT_ADMIN', 'AGENT')),
    active        boolean     not null default true,
    created_at    timestamptz not null default now(),
    updated_at    timestamptz not null default now(),
    -- target for composite foreign keys that keep references inside one tenant
    unique (tenant_id, id),
    check (email = lower(email))
);
-- Login is by email alone, so emails are unique across all offices.
create unique index users_email_key on users (email);
create index users_tenant_id_idx on users (tenant_id);

alter table users enable row level security;
alter table users force row level security;
create policy tenant_isolation on users
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

create table refresh_tokens (
    id         uuid primary key,
    tenant_id  uuid        not null references tenants (id),
    user_id    uuid        not null,
    expires_at timestamptz not null,
    revoked_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    foreign key (tenant_id, user_id) references users (tenant_id, id) on delete cascade
);
create index refresh_tokens_tenant_id_idx on refresh_tokens (tenant_id);
create index refresh_tokens_user_idx on refresh_tokens (tenant_id, user_id);

alter table refresh_tokens enable row level security;
alter table refresh_tokens force row level security;
create policy tenant_isolation on refresh_tokens
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on tenants, users, refresh_tokens to estate_app;

-- Login happens before the tenant is known. These SECURITY DEFINER functions run as the migration user, which
-- must be a superuser or have BYPASSRLS (the postgres Docker image's POSTGRES_USER is a superuser). They expose
-- only what authentication/bootstrap needs, never whole rows.
create function auth_find_login(p_email text)
    returns table (user_id uuid, tenant_id uuid, password_hash text, active boolean)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select u.id, u.tenant_id, u.password_hash, u.active from users u where u.email = lower(p_email)
$$;

-- Used once at start-up to decide whether the first office must be created from configuration.
create function app_has_any_tenant() returns boolean
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select exists (select 1 from tenants) $$;

revoke all on function auth_find_login(text), app_has_any_tenant() from public;
grant execute on function auth_find_login(text), app_has_any_tenant() to estate_app;
