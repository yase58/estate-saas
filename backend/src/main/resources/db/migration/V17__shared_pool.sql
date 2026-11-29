-- Shared pool between offices (#16).
--
-- Each listing and inquiry is PRIVATE (office only, default), POOL_MASKED (in the pool, who has it is hidden) or
-- POOL_OPEN (in the pool with the office and agent). Other offices read pooled rows only through the SECURITY
-- DEFINER functions below, which never return the listing's owner contact, phone, address or source, nor anything
-- about an inquiry's customer. RLS on listings and inquiries is unchanged.

alter table listings
    add column visibility text not null default 'PRIVATE' check (visibility in ('PRIVATE', 'POOL_MASKED', 'POOL_OPEN'));
alter table inquiries
    add column visibility text not null default 'PRIVATE' check (visibility in ('PRIVATE', 'POOL_MASKED', 'POOL_OPEN'));
create index listings_pool_idx on listings (visibility) where visibility <> 'PRIVATE';
create index inquiries_pool_idx on inquiries (visibility) where visibility <> 'PRIVATE';

-- Active pooled listings of the other active offices. Office and agent only when POOL_OPEN; the description only
-- when POOL_OPEN (agents write contact details into it). tenant_id is opaque and used for contact requests.
create function pool_listings()
    returns table (id uuid, tenant_id uuid, visibility text, deal_type text, property_type text, title text,
                   province_id int, district_id int, neighbourhood_name text, price numeric, area_gross int,
                   area_net int, room_type text, floor text, building_age smallint, deed_status text,
                   mortgage_eligible boolean, description text, office_name text, agent_name text,
                   agent_email text, updated_at timestamptz)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select l.id, l.tenant_id, l.visibility, l.deal_type, l.property_type, l.title, l.province_id, l.district_id,
           n.name, l.price, l.area_gross, l.area_net, l.room_type, l.floor, l.building_age, l.deed_status,
           l.mortgage_eligible,
           case when l.visibility = 'POOL_OPEN' then l.description end,
           case when l.visibility = 'POOL_OPEN' then t.name end,
           case when l.visibility = 'POOL_OPEN' then u.full_name end,
           case when l.visibility = 'POOL_OPEN' then u.email end,
           l.updated_at
    from listings l
    join tenants t on t.id = l.tenant_id and t.active
    join users u on u.id = l.owner_user_id
    left join neighbourhoods n on n.id = l.neighbourhood_id
    where l.visibility <> 'PRIVATE'
      and l.status = 'ACTIVE'
      and app_current_tenant() is not null
      and l.tenant_id <> app_current_tenant()
$$;

-- Open pooled inquiries of the other active offices: what is searched for, never who searches.
create function pool_inquiries()
    returns table (id uuid, tenant_id uuid, visibility text, deal_type text, property_type text, province_id int,
                   district_ids int[], area_min int, area_max int, room_types text[], budget_min numeric,
                   budget_max numeric, mortgage boolean, office_name text, agent_name text, agent_email text,
                   updated_at timestamptz)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select i.id, i.tenant_id, i.visibility, i.deal_type, i.property_type, i.province_id, i.district_ids,
           i.area_min, i.area_max, i.room_types, i.budget_min, i.budget_max, i.mortgage,
           case when i.visibility = 'POOL_OPEN' then t.name end,
           case when i.visibility = 'POOL_OPEN' then u.full_name end,
           case when i.visibility = 'POOL_OPEN' then u.email end,
           i.updated_at
    from inquiries i
    join tenants t on t.id = i.tenant_id and t.active
    join users u on u.id = i.owner_user_id
    where i.visibility <> 'PRIVATE'
      and i.status = 'OPEN'
      and app_current_tenant() is not null
      and i.tenant_id <> app_current_tenant()
$$;

revoke all on function pool_listings(), pool_inquiries() from public;
grant execute on function pool_listings(), pool_inquiries() to estate_app;

-- Matches of this office's inquiries with other offices' pooled listings. Owned by the inquiry's office; the
-- listing lives in another office, so it has no foreign key and is re-read through pool_listings().
create table pool_matches (
    id                uuid primary key,
    tenant_id         uuid        not null references tenants (id),
    inquiry_id        uuid        not null,
    listing_id        uuid        not null,
    listing_tenant_id uuid        not null,
    score             smallint    not null check (score between 0 and 100),
    reasons           text[]      not null default '{}',
    status            text        not null default 'NEW' check (status in ('NEW', 'CONTACTED', 'DISMISSED')),
    active            boolean     not null default true,
    created_at        timestamptz not null default now(),
    updated_at        timestamptz not null default now(),
    unique (tenant_id, inquiry_id, listing_id),
    foreign key (tenant_id, inquiry_id) references inquiries (tenant_id, id) on delete cascade
);
create index pool_matches_tenant_id_idx on pool_matches (tenant_id);
create index pool_matches_listing_idx on pool_matches (tenant_id, listing_id);

alter table pool_matches enable row level security;
alter table pool_matches force row level security;
create policy tenant_isolation on pool_matches
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on pool_matches to estate_app;

-- A request from one office (tenant_id) to the office holding a pooled record (target_tenant_id). The one row is
-- shared by exactly these two offices: the requester creates it, only the target answers it. Each side's people
-- are copied in as names and emails, so neither office ever reads the other's users table.
create table contact_requests (
    id                   uuid primary key,
    tenant_id            uuid        not null references tenants (id),
    requester_user_id    uuid        not null,
    requester_name       text        not null,
    requester_email      text        not null,
    requester_office     text        not null,
    target_tenant_id     uuid        not null references tenants (id),
    subject_type         text        not null check (subject_type in ('LISTING', 'INQUIRY')),
    subject_id           uuid        not null,
    subject_title        text        not null,
    message              text        not null default '',
    status               text        not null default 'PENDING' check (status in ('PENDING', 'ACCEPTED', 'DECLINED')),
    responder_name       text,
    responder_email      text,
    responder_office     text,
    response_note        text,
    responded_at         timestamptz,
    created_at           timestamptz not null default now(),
    updated_at           timestamptz not null default now(),
    check (tenant_id <> target_tenant_id),
    foreign key (tenant_id, requester_user_id) references users (tenant_id, id)
);
create index contact_requests_tenant_id_idx on contact_requests (tenant_id);
create index contact_requests_target_idx on contact_requests (target_tenant_id);
-- one open request per subject and requesting agent
create unique index contact_requests_pending_uq on contact_requests (requester_user_id, subject_id)
    where status = 'PENDING';

alter table contact_requests enable row level security;
alter table contact_requests force row level security;
create policy parties_read on contact_requests for select
    using (tenant_id = app_current_tenant() or target_tenant_id = app_current_tenant());
create policy requester_insert on contact_requests for insert
    with check (tenant_id = app_current_tenant());
create policy target_answers on contact_requests for update
    using (target_tenant_id = app_current_tenant())
    with check (target_tenant_id = app_current_tenant());

grant select, insert, update on contact_requests to estate_app;
