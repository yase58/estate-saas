-- Projects (#7): construction/housing projects of an office with an ordered image gallery. Customers are linked
-- through their free-text tags ("İlgilendiği projeler"), which use the project name.

create table projects (
    id            uuid primary key,
    tenant_id     uuid           not null references tenants (id),
    name          text           not null,
    category      text           not null default 'RESIDENTIAL'
        check (category in ('RESIDENTIAL', 'COMMERCIAL', 'MIXED', 'VILLA', 'LAND')),
    location      text,
    room_types    text[]         not null default '{}',
    price_min     numeric(15, 2) check (price_min >= 0),
    price_max     numeric(15, 2) check (price_max >= 0),
    payment_plan  text,
    delivery_date date,
    highlights    text,
    description   text           not null default '',
    created_by    uuid           not null,
    created_at    timestamptz    not null default now(),
    updated_at    timestamptz    not null default now(),
    unique (tenant_id, id),
    check (price_min is null or price_max is null or price_min <= price_max),
    foreign key (tenant_id, created_by) references users (tenant_id, id)
);
create index projects_tenant_id_idx on projects (tenant_id);
create index projects_created_by_idx on projects (tenant_id, created_by);
-- one project per name and office, ignoring case (names double as customer tags)
create unique index projects_name_uq on projects (tenant_id, lower(name));

alter table projects enable row level security;
alter table projects force row level security;
create policy tenant_isolation on projects
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

create table project_images (
    id           uuid primary key,
    tenant_id    uuid        not null references tenants (id),
    project_id   uuid        not null,
    path         text        not null,           -- relative to app.storage-dir: {tenant}/projects/{project}/{id}.{ext}
    content_type text        not null check (content_type in ('image/jpeg', 'image/png', 'image/webp')),
    size         bigint      not null check (size > 0),
    position     int         not null,
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now(),
    foreign key (tenant_id, project_id) references projects (tenant_id, id) on delete cascade
);
create index project_images_tenant_id_idx on project_images (tenant_id);
create index project_images_project_idx on project_images (tenant_id, project_id, position);

alter table project_images enable row level security;
alter table project_images force row level security;
create policy tenant_isolation on project_images
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on projects, project_images to estate_app;
