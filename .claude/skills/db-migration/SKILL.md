---
name: db-migration
description: Create or change the PostgreSQL schema with a Flyway migration, including tenant_id and row-level-security for tenant-owned tables. Use whenever a table, column, index, constraint or RLS policy is added or changed.
---

# Database migration

Schema changes happen **only** through Flyway files in
`backend/src/main/resources/db/migration/`. Hibernate runs with `ddl-auto=validate`, so entity and migration must
match exactly.

## Rules

- File name: `V{next}__{snake_case_description}.sql` — check existing files for the next number. Never edit a
  migration that has been pushed; add a new one.
- Table names plural snake_case (`customers`, `project_media`). Columns snake_case.
- Primary key `id uuid primary key` (generated in the application, UUIDv7).
- Every table: `created_at timestamptz not null default now()`, `updated_at timestamptz not null default now()`.
- Money: `numeric(15,2)`, TRY only — no currency column (ADR-0007).
- Agent-owned business rows (customers, …) also carry `owner_user_id uuid not null references users (id)` (ADR-0006).
- Enums: `text` + `check (col in (...))` (easier to evolve than PG enums). Keep values UPPER_SNAKE matching the
  Java enum.
- Foreign keys always indexed.
- Fuzzy search on names: `create index ... using gin (full_name gin_trgm_ops)` (requires `pg_trgm`, enabled in the
  first migration).

## Tenant-owned tables (almost all of them)

```sql
create table customers (
    id          uuid primary key,
    tenant_id   uuid not null references tenants (id),
    -- ... columns ...
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);
create index customers_tenant_id_idx on customers (tenant_id);

alter table customers enable row level security;
alter table customers force row level security;
create policy tenant_isolation on customers
    using (tenant_id = current_setting('app.tenant_id', true)::uuid)
    with check (tenant_id = current_setting('app.tenant_id', true)::uuid);
```

- Unique constraints that are per tenant must include `tenant_id` (e.g. `unique (tenant_id, phone)`).
- Child tables (e.g. `project_media`) still carry their own `tenant_id` so RLS works without joins.
- Grant the application role access in the same migration if the role setup from ADR-0003 exists
  (`grant select, insert, update, delete on <table> to estate_app;`).

## After writing the migration

1. Update/create the JPA entity (`@TenantId` on `tenantId`).
2. `make backend-test` — the Testcontainers context test fails if entity and schema disagree.
3. Add/extend a test proving cross-tenant reads return nothing and cross-tenant writes fail.
