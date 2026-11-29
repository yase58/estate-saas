-- A browser's push endpoint belongs to exactly one user of one office (#18 review): when a device changes
-- hands (logout and login of someone else, even in another office), the new subscriber takes it over and the
-- previous owner's notices stop.

alter table push_subscriptions drop constraint push_subscriptions_tenant_id_endpoint_key;
create unique index push_subscriptions_endpoint_uq on push_subscriptions (endpoint);

-- Removes the endpoint from every other office; nothing is returned.
create function app_claim_push_endpoint(p_endpoint text) returns void
    language sql volatile security definer
    set search_path = public, pg_temp
as $$
    delete from push_subscriptions
    where endpoint = p_endpoint and tenant_id is distinct from app_current_tenant()
$$;

revoke all on function app_claim_push_endpoint(text) from public;
grant execute on function app_claim_push_endpoint(text) to estate_app;
