-- Customer tags (project names / labels until Phase 2 links real projects) and indexes for list filters (#3).

alter table customers add column tags text[] not null default '{}';
create index customers_tags_idx on customers using gin (tags);
create index customers_filter_idx on customers (tenant_id, temperature, score);
create index customers_updated_idx on customers (tenant_id, updated_at desc);

-- Phone search matches on digits of the stored E.164 value.
create index customers_phone_trgm_idx on customers using gin (phone gin_trgm_ops);

-- Accent/case-insensitive matching for Turkish names: "ozturk" finds "Öztürk", "ISIK" finds "Işık".
create extension if not exists unaccent;

create function app_search_norm(t text) returns text
    language sql immutable parallel safe
as $$ select lower(public.unaccent('public.unaccent'::regdictionary, translate(t, 'İIı', 'iii'))) $$;

create index customers_full_name_norm_trgm_idx on customers using gin (app_search_norm(full_name) gin_trgm_ops);
