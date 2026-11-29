-- The platform office was saved before its flag was set, and the flag is not updatable, so it was stored as a
-- customer office: listed among the offices, counted as a pool participant and visited by the nightly jobs.
-- The office holding the platform operator is the platform office.
update tenants t set platform = true
where not exists (select 1 from tenants where platform)
  and t.id = (select u.tenant_id from users u where u.role = 'SUPER_ADMIN' order by u.created_at limit 1)
  and not exists (select 1 from users u where u.tenant_id = t.id and u.role <> 'SUPER_ADMIN');
