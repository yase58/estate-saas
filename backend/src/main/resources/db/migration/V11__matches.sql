-- Rule-based inquiry <-> listing matches (#11), recalculated whenever either side is saved. The agent's
-- follow-up state survives recalculation.
create table matches (
    id          uuid primary key,
    tenant_id   uuid        not null references tenants (id),
    inquiry_id  uuid        not null,
    listing_id  uuid        not null,
    score       smallint    not null check (score between 0 and 100),
    reasons     text[]      not null default '{}',
    status      text        not null default 'NEW' check (status in ('NEW', 'CONTACTED', 'DISMISSED')),
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now(),
    unique (tenant_id, inquiry_id, listing_id),
    foreign key (tenant_id, inquiry_id) references inquiries (tenant_id, id) on delete cascade,
    foreign key (tenant_id, listing_id) references listings (tenant_id, id) on delete cascade
);
create index matches_tenant_id_idx on matches (tenant_id);
create index matches_listing_idx on matches (tenant_id, listing_id);
create index matches_score_idx on matches (tenant_id, score desc);

alter table matches enable row level security;
alter table matches force row level security;
create policy tenant_isolation on matches
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on matches to estate_app;
