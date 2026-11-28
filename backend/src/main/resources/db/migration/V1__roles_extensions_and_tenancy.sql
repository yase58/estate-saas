-- Extensions, the application role and the tenant-context helper (ADR-0003).
-- Flyway runs as the schema owner; the application connects as estate_app, which is NOT a superuser and
-- has NOBYPASSRLS, so row-level security always applies to it.

create extension if not exists pg_trgm;

do $$
begin
    if not exists (select 1 from pg_roles where rolname = 'estate_app') then
        execute format('create role estate_app login nosuperuser nocreatedb nocreaterole nobypassrls password %L',
                       '${app_db_password}');
    else
        execute format('alter role estate_app login nosuperuser nocreatedb nocreaterole nobypassrls password %L',
                       '${app_db_password}');
    end if;
end
$$;

grant usage on schema public to estate_app;
alter default privileges in schema public grant select, insert, update, delete on tables to estate_app;
alter default privileges in schema public grant usage, select on sequences to estate_app;

-- JobRunr keeps its own tables in a schema owned by the application role (no tenant data in there:
-- jobs only carry ids, see ADR-0003).
create schema if not exists jobrunr authorization estate_app;

-- The tenant of the current connection, set by the backend on every connection checkout.
-- Returns null when unset, which makes every RLS policy below match nothing.
create function app_current_tenant() returns uuid
    language sql stable
as $$ select nullif(current_setting('app.tenant_id', true), '')::uuid $$;
