-- Audit log for critical data access and changes (#19): exports, deletions, merges, imports, shared contact
-- details, user and access changes, and every action of the platform operator inside an office. Append-only:
-- the application can add and read entries, never change or remove them.

create table audit_events (
    id            uuid primary key,
    tenant_id     uuid        not null references tenants (id),
    -- no foreign key: the platform operator lives in another office (V16)
    actor_user_id uuid,
    actor_label   text        not null,
    action        text        not null,
    subject_type  text,
    subject_id    uuid,
    detail        text        not null default '',
    created_at    timestamptz not null default now(),
    updated_at    timestamptz not null default now()
);
create index audit_events_tenant_time_idx on audit_events (tenant_id, created_at desc);

alter table audit_events enable row level security;
alter table audit_events force row level security;
create policy tenant_isolation on audit_events
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

revoke all on audit_events from estate_app;
grant select, insert on audit_events to estate_app;
