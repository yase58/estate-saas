-- Morning briefing, cooling-customer alerts and Web Push (#18).

-- After how many days without contact a HOT or POSITIVE customer gets an automatic follow-up (per office).
alter table tenants
    add column cooling_alert_days int not null default 7 check (cooling_alert_days between 1 and 90);

-- Automatic follow-ups are marked, so the daily job creates at most one open per customer.
alter table tasks add column auto boolean not null default false;

-- A browser (PWA) of a user that receives push notifications. Endpoint and keys come from the browser's
-- PushSubscription; nothing else about the device is stored.
create table push_subscriptions (
    id         uuid primary key,
    tenant_id  uuid        not null references tenants (id),
    user_id    uuid        not null,
    endpoint   text        not null check (endpoint like 'https://%'),
    p256dh     text        not null,
    auth       text        not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (tenant_id, endpoint),
    foreign key (tenant_id, user_id) references users (tenant_id, id) on delete cascade
);
create index push_subscriptions_tenant_id_idx on push_subscriptions (tenant_id);
create index push_subscriptions_user_idx on push_subscriptions (tenant_id, user_id);

alter table push_subscriptions enable row level security;
alter table push_subscriptions force row level security;
create policy tenant_isolation on push_subscriptions
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on push_subscriptions to estate_app;
