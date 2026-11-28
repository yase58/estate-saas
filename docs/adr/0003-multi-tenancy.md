# ADR-0003: Multi-tenancy with a shared schema, Hibernate tenant discriminator and PostgreSQL RLS

- Status: Accepted (implemented in issue #2)
- Date: 2026-11-28

## Context

Each real-estate office (tenant) must only ever see its own customers, notes and tasks. Later (Phase 4) offices
share selected listings through a pool. A leak between tenants is the most damaging failure the product can have.

## Decision

1. **Shared schema, `tenant_id` column** on every tenant-owned table.
2. **Application layer:** Hibernate `@TenantId` on entities, with a `CurrentTenantIdentifierResolver` reading the
   tenant from the authenticated JWT (`tenant_id` claim). Hibernate adds the filter to every query and sets the
   column on insert.
3. **Database layer (defence in depth):** row-level security on every tenant-owned table (`enable` + `force`), policy
   `tenant_id = app_current_tenant()` (reads the `app.tenant_id` setting). The backend's `DataSource` wrapper sets
   `app.tenant_id` on **every connection checkout** from the pool (empty when no tenant is bound), so a pooled
   connection never carries another request's tenant. The tenant is bound per request in a `ScopedValue`
   (`TenantContext`); switching tenant inside an open transaction is rejected.
4. **Roles:** Flyway migrates as the schema owner; the application connects as a separate role `estate_app` that is
   **not** a superuser and has `NOBYPASSRLS` (superusers and `BYPASSRLS` roles skip RLS, which would silently
   disable the safety net). Cross-tenant platform operations (super admin, shared pool matching) use explicitly
   designed views/functions, not RLS bypass.
5. **Background jobs** carry the tenant id as a parameter and set the tenant context before touching data
   (`TenantJobRequest` + `TenantJobHandler`, enqueued via `TenantJobs`). JobRunr's own tables live in a separate
   `jobrunr` schema owned by `estate_app` (no tenant data there).
6. **Files** are stored under `{storage-dir}/{tenant_id}/...`.
7. **Pre-tenant operations** (login by email, first-start bootstrap check) use narrow `SECURITY DEFINER` SQL
   functions that return only the needed columns; the migration user must be a superuser or have `BYPASSRLS`.

## Consequences

- Every feature needs a cross-tenant test (tenant B gets nothing / 404 for tenant A's rows).
- The Phase 4 shared pool is built on top: pool-visible data is exposed through dedicated queries that respect
  `sharing_scope` and mask contact data for `POOL_MASKED`.
