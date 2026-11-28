-- Core CRM tables (issue #2). Feature issues (#3, #4, #5) extend them with further columns.

create table customers (
    id              uuid primary key,
    tenant_id       uuid          not null references tenants (id),
    owner_user_id   uuid          not null,
    full_name       text          not null,
    phone           text,                          -- E.164, e.g. +905321234567
    email           text,
    temperature     text          not null default 'WARM'
        check (temperature in ('COLD', 'WARM', 'HOT', 'POSITIVE', 'PASSIVE')),
    score           smallint      not null default 50 check (score between 0 and 100),
    budget_min      numeric(15, 2) check (budget_min >= 0),
    budget_max      numeric(15, 2) check (budget_max >= 0),
    budget_note     text,
    description     text          not null default '',
    last_contact_at timestamptz,
    created_at      timestamptz   not null default now(),
    updated_at      timestamptz   not null default now(),
    unique (tenant_id, id),
    check (budget_min is null or budget_max is null or budget_min <= budget_max),
    foreign key (tenant_id, owner_user_id) references users (tenant_id, id)
);
create index customers_tenant_id_idx on customers (tenant_id);
create index customers_owner_idx on customers (tenant_id, owner_user_id);
create index customers_phone_idx on customers (tenant_id, phone);
create index customers_full_name_trgm_idx on customers using gin (full_name gin_trgm_ops);

alter table customers enable row level security;
alter table customers force row level security;
create policy tenant_isolation on customers
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

create table interactions (
    id             uuid primary key,
    tenant_id      uuid        not null references tenants (id),
    customer_id    uuid        not null,
    author_user_id uuid        not null,
    source         text        not null check (source in ('TEXT', 'VOICE', 'CALL', 'MEETING', 'WHATSAPP', 'IMPORT')),
    body           text        not null default '',
    occurred_at    timestamptz not null default now(),
    created_at     timestamptz not null default now(),
    updated_at     timestamptz not null default now(),
    foreign key (tenant_id, customer_id) references customers (tenant_id, id) on delete cascade,
    foreign key (tenant_id, author_user_id) references users (tenant_id, id)
);
create index interactions_tenant_id_idx on interactions (tenant_id);
create index interactions_customer_idx on interactions (tenant_id, customer_id, occurred_at desc);
create index interactions_author_idx on interactions (tenant_id, author_user_id);

alter table interactions enable row level security;
alter table interactions force row level security;
create policy tenant_isolation on interactions
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

create table tasks (
    id               uuid primary key,
    tenant_id        uuid        not null references tenants (id),
    customer_id      uuid,
    assignee_user_id uuid        not null,
    title            text        not null,
    notes            text,
    due_at           timestamptz not null,
    done_at          timestamptz,
    created_at       timestamptz not null default now(),
    updated_at       timestamptz not null default now(),
    foreign key (tenant_id, customer_id) references customers (tenant_id, id) on delete cascade,
    foreign key (tenant_id, assignee_user_id) references users (tenant_id, id)
);
create index tasks_tenant_id_idx on tasks (tenant_id);
create index tasks_customer_idx on tasks (tenant_id, customer_id);
create index tasks_assignee_due_idx on tasks (tenant_id, assignee_user_id, due_at) where done_at is null;

alter table tasks enable row level security;
alter table tasks force row level security;
create policy tenant_isolation on tasks
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on customers, interactions, tasks to estate_app;
