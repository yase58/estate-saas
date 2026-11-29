-- Calendar subscription feeds (#26) and live WhatsApp Business connections (#25).
--
-- Both are reached by outside services (calendar apps, Meta's webhook) that carry no login, so the request names a
-- secret (feed token) or an id (connection). Narrow SECURITY DEFINER functions resolve it to the office and user;
-- everything after that runs in the office's tenant context under RLS as usual.

create table calendar_feeds (
    id           uuid primary key,
    tenant_id    uuid        not null references tenants (id),
    user_id      uuid        not null,
    token_hash   bytea       not null unique,
    -- the token itself, encrypted (SecretBox), so the user can copy the link again
    token_sealed text        not null,
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now(),
    unique (tenant_id, user_id),
    foreign key (tenant_id, user_id) references users (tenant_id, id) on delete cascade
);

alter table calendar_feeds enable row level security;
alter table calendar_feeds force row level security;
create policy tenant_isolation on calendar_feeds
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on calendar_feeds to estate_app;

-- The owner of a feed token, if the user and the office are still active.
create function calendar_feed_owner(p_token_hash bytea)
    returns table (tenant_id uuid, user_id uuid)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select f.tenant_id, f.user_id
    from calendar_feeds f
    join users u on u.tenant_id = f.tenant_id and u.id = f.user_id and u.active and u.role <> 'SUPER_ADMIN'
    join tenants t on t.id = f.tenant_id and t.active and not t.platform
    where f.token_hash = p_token_hash
$$;

revoke all on function calendar_feed_owner(bytea) from public;
grant execute on function calendar_feed_owner(bytea) to estate_app;

create table whatsapp_connections (
    id                  uuid primary key,
    tenant_id           uuid        not null references tenants (id),
    user_id             uuid        not null,
    -- Meta's id of the business phone number; a number belongs to one connection across all offices
    phone_number_id     text        not null unique check (phone_number_id ~ '^[0-9]{5,30}$'),
    display_phone       text,
    access_token_sealed text        not null,
    app_secret_sealed   text        not null,
    verify_token        text        not null,
    last_event_at       timestamptz,
    last_error          text,
    created_at          timestamptz not null default now(),
    updated_at          timestamptz not null default now(),
    unique (tenant_id, user_id),
    foreign key (tenant_id, user_id) references users (tenant_id, id) on delete cascade
);

alter table whatsapp_connections enable row level security;
alter table whatsapp_connections force row level security;
create policy tenant_isolation on whatsapp_connections
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on whatsapp_connections to estate_app;

-- The office of a connection named in a webhook URL, if its user and office are still active.
create function whatsapp_connection_tenant(p_id uuid)
    returns uuid
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select c.tenant_id
    from whatsapp_connections c
    join users u on u.tenant_id = c.tenant_id and u.id = c.user_id and u.active and u.role <> 'SUPER_ADMIN'
    join tenants t on t.id = c.tenant_id and t.active and not t.platform
    where c.id = p_id
$$;

-- Whether a phone number id is already connected, in any office (a number cannot be connected twice).
create function whatsapp_number_taken(p_phone_number_id text, p_except uuid)
    returns boolean
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select exists (select 1 from whatsapp_connections
                   where phone_number_id = p_phone_number_id and id is distinct from p_except)
$$;

revoke all on function whatsapp_connection_tenant(uuid), whatsapp_number_taken(text, uuid) from public;
grant execute on function whatsapp_connection_tenant(uuid), whatsapp_number_taken(text, uuid) to estate_app;
