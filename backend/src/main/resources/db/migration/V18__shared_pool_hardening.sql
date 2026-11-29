-- Shared pool hardening (#16 review).
--
-- 1. Descriptions never leave the office: voice-note transcripts are appended to them and may carry an owner's
--    name, phone or address. The pool shows the structured fields only.
-- 2. Only open customer offices take part, on both sides; a departed agent is not published.
-- 3. contact_requests invariants are enforced by the database, not only by the service: a request can only be
--    created PENDING about a record that is really in the pool of the named office, only the answer columns can
--    change, status only moves forward, and nothing is deleted.

create function app_office_takes_part(p_tenant uuid) returns boolean
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select exists (select 1 from tenants where id = p_tenant and active and not platform) $$;

-- Offices whose background work should run (open customer offices).
create function app_active_office_ids() returns setof uuid
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select id from tenants where active and not platform order by id $$;

revoke all on function app_office_takes_part(uuid), app_active_office_ids() from public;
grant execute on function app_office_takes_part(uuid), app_active_office_ids() to estate_app;

drop function pool_listings();
create function pool_listings()
    returns table (id uuid, tenant_id uuid, visibility text, deal_type text, property_type text, title text,
                   province_id int, district_id int, neighbourhood_name text, price numeric, area_gross int,
                   area_net int, room_type text, floor text, building_age smallint, deed_status text,
                   mortgage_eligible boolean, office_name text, agent_name text, agent_email text,
                   updated_at timestamptz)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select l.id, l.tenant_id, l.visibility, l.deal_type, l.property_type, l.title, l.province_id, l.district_id,
           n.name, l.price, l.area_gross, l.area_net, l.room_type, l.floor, l.building_age, l.deed_status,
           l.mortgage_eligible,
           case when l.visibility = 'POOL_OPEN' then t.name end,
           case when l.visibility = 'POOL_OPEN' and u.active then u.full_name end,
           case when l.visibility = 'POOL_OPEN' and u.active then u.email end,
           l.updated_at
    from listings l
    join tenants t on t.id = l.tenant_id and t.active and not t.platform
    join users u on u.id = l.owner_user_id
    left join neighbourhoods n on n.id = l.neighbourhood_id
    where l.visibility <> 'PRIVATE'
      and l.status = 'ACTIVE'
      and app_current_tenant() is not null
      and l.tenant_id <> app_current_tenant()
      and app_office_takes_part(app_current_tenant())
$$;

drop function pool_inquiries();
create function pool_inquiries()
    returns table (id uuid, tenant_id uuid, visibility text, deal_type text, property_type text, province_id int,
                   district_ids int[], area_min int, area_max int, room_types text[], budget_min numeric,
                   budget_max numeric, mortgage boolean, office_name text, agent_name text, agent_email text,
                   updated_at timestamptz)
    language sql stable security definer
    set search_path = public, pg_temp
as $$
    select i.id, i.tenant_id, i.visibility, i.deal_type, i.property_type, i.province_id, i.district_ids,
           i.area_min, i.area_max, i.room_types, i.budget_min, i.budget_max, i.mortgage,
           case when i.visibility = 'POOL_OPEN' then t.name end,
           case when i.visibility = 'POOL_OPEN' and u.active then u.full_name end,
           case when i.visibility = 'POOL_OPEN' and u.active then u.email end,
           i.updated_at
    from inquiries i
    join tenants t on t.id = i.tenant_id and t.active and not t.platform
    join users u on u.id = i.owner_user_id
    where i.visibility <> 'PRIVATE'
      and i.status = 'OPEN'
      and app_current_tenant() is not null
      and i.tenant_id <> app_current_tenant()
      and app_office_takes_part(app_current_tenant())
$$;

revoke all on function pool_listings(), pool_inquiries() from public;
grant execute on function pool_listings(), pool_inquiries() to estate_app;

-- contact_requests: creation only as a fresh request about a record pooled by the target office.
drop policy requester_insert on contact_requests;
create policy requester_insert on contact_requests for insert
    with check (
        tenant_id = app_current_tenant()
        and status = 'PENDING'
        and responder_name is null and responder_email is null and responder_office is null
        and response_note is null and responded_at is null
        and ((subject_type = 'LISTING'
              and exists (select 1 from pool_listings() p where p.id = subject_id and p.tenant_id = target_tenant_id))
          or (subject_type = 'INQUIRY'
              and exists (select 1 from pool_inquiries() p where p.id = subject_id and p.tenant_id = target_tenant_id)))
    );

-- the target answers; nothing else about a request can change
revoke update, delete on contact_requests from estate_app;
grant update (status, responder_name, responder_email, responder_office, response_note, responded_at, updated_at)
    on contact_requests to estate_app;

create function contact_requests_answer_once() returns trigger
    language plpgsql
as $$
begin
    if old.status <> 'PENDING' or new.status not in ('ACCEPTED', 'DECLINED') then
        raise exception 'contact request % can only be answered once', old.id using errcode = 'check_violation';
    end if;
    return new;
end
$$;

create trigger contact_requests_answer_once
    before update on contact_requests
    for each row execute function contact_requests_answer_once();
