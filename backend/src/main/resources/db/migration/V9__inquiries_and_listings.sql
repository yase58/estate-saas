-- Classic real estate (#9): inquiries (what a customer looks for) and listings (properties the office markets).
-- Locations use the fixed list of V8 so that rule-based matching (#11) compares ids, not spellings.

create table inquiries (
    id                uuid primary key,
    tenant_id         uuid           not null references tenants (id),
    customer_id       uuid           not null,
    owner_user_id     uuid           not null,   -- follows the customer's agent (ADR-0006)
    deal_type         text           not null check (deal_type in ('SALE', 'RENT')),
    property_type     text           not null check (property_type in ('APARTMENT', 'VILLA', 'DETACHED', 'LAND', 'COMMERCIAL')),
    province_id       int references provinces (id),
    district_ids      int[]          not null default '{}',
    neighbourhood_ids uuid[]         not null default '{}',
    area_min          int check (area_min >= 0),
    area_max          int check (area_max >= 0),
    room_types        text[]         not null default '{}',
    budget_min        numeric(15, 2) check (budget_min >= 0),
    budget_max        numeric(15, 2) check (budget_max >= 0),
    mortgage          boolean        not null default false,   -- will use a bank loan
    trade_in          boolean        not null default false,   -- offers a property in exchange
    urgency_note      text,
    status            text           not null default 'OPEN' check (status in ('OPEN', 'CLOSED')),
    description       text           not null default '',
    created_at        timestamptz    not null default now(),
    updated_at        timestamptz    not null default now(),
    unique (tenant_id, id),
    check (area_min is null or area_max is null or area_min <= area_max),
    check (budget_min is null or budget_max is null or budget_min <= budget_max),
    foreign key (tenant_id, customer_id) references customers (tenant_id, id) on delete cascade,
    foreign key (tenant_id, owner_user_id) references users (tenant_id, id)
);
create index inquiries_tenant_id_idx on inquiries (tenant_id);
create index inquiries_customer_idx on inquiries (tenant_id, customer_id);
create index inquiries_owner_idx on inquiries (tenant_id, owner_user_id, status);
create index inquiries_province_idx on inquiries (tenant_id, province_id) where status = 'OPEN';

alter table inquiries enable row level security;
alter table inquiries force row level security;
create policy tenant_isolation on inquiries
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

create table listings (
    id                uuid primary key,
    tenant_id         uuid           not null references tenants (id),
    owner_user_id     uuid           not null,   -- responsible agent
    deal_type         text           not null check (deal_type in ('SALE', 'RENT')),
    property_type     text           not null check (property_type in ('APARTMENT', 'VILLA', 'DETACHED', 'LAND', 'COMMERCIAL')),
    title             text           not null,
    status            text           not null default 'ACTIVE' check (status in ('ACTIVE', 'PASSIVE', 'CLOSED')),
    contact_name      text,                      -- owner / source person
    contact_phone     text,                      -- E.164
    source            text,                      -- how the listing came in (sign, referral, portal …)
    province_id       int references provinces (id),
    district_id       int references districts (id),
    neighbourhood_id  uuid,
    address           text,
    price             numeric(15, 2) check (price >= 0),
    area_gross        int check (area_gross >= 0),
    area_net          int check (area_net >= 0),
    room_type         text,
    floor             text,
    building_age      smallint check (building_age >= 0),
    deed_status       text check (deed_status in ('CONDOMINIUM', 'CONSTRUCTION_SERVITUDE', 'SHARED', 'DETACHED_DEED',
                                                  'LAND_DEED', 'COOPERATIVE')),
    facades           text[]         not null default '{}',
    mortgage_eligible boolean        not null default false,
    description       text           not null default '',
    created_at        timestamptz    not null default now(),
    updated_at        timestamptz    not null default now(),
    unique (tenant_id, id),
    foreign key (tenant_id, owner_user_id) references users (tenant_id, id),
    foreign key (tenant_id, neighbourhood_id) references neighbourhoods (tenant_id, id)
);
create index listings_tenant_id_idx on listings (tenant_id);
create index listings_owner_idx on listings (tenant_id, owner_user_id);
create index listings_location_idx on listings (tenant_id, province_id, district_id) where status = 'ACTIVE';
create index listings_neighbourhood_idx on listings (tenant_id, neighbourhood_id);
create index listings_title_trgm_idx on listings using gin (app_search_norm(title) gin_trgm_ops);

alter table listings enable row level security;
alter table listings force row level security;
create policy tenant_isolation on listings
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

create table listing_images (
    id           uuid primary key,
    tenant_id    uuid        not null references tenants (id),
    listing_id   uuid        not null,
    path         text        not null,
    content_type text        not null check (content_type in ('image/jpeg', 'image/png', 'image/webp')),
    size         bigint      not null check (size > 0),
    position     int         not null,
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now(),
    foreign key (tenant_id, listing_id) references listings (tenant_id, id) on delete cascade
);
create index listing_images_tenant_id_idx on listing_images (tenant_id);
create index listing_images_listing_idx on listing_images (tenant_id, listing_id, position);

alter table listing_images enable row level security;
alter table listing_images force row level security;
create policy tenant_isolation on listing_images
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on inquiries, listings, listing_images to estate_app;
