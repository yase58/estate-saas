-- Voice notes (#4): audio file + local transcription state on interactions, and the tenant list for
-- platform-wide maintenance jobs (audio retention).

alter table interactions
    add column transcript_status  text check (transcript_status in ('PENDING', 'DONE', 'FAILED')),
    add column transcript_error   text,
    add column original_body      text,          -- machine transcript, kept when the agent corrects it
    add column audio_path         text,          -- relative to app.storage-dir: {tenant}/audio/{id}.{ext}
    add column audio_content_type text,
    add column audio_size         bigint,
    add column audio_deleted_at   timestamptz;

alter table interactions
    add constraint interactions_voice_status_check check (source <> 'VOICE' or transcript_status is not null);

-- retention job: recordings that still have a file, oldest first
create index interactions_audio_retention_idx on interactions (tenant_id, created_at) where audio_path is not null;

-- Maintenance jobs iterate offices and then work inside each tenant's context; this is the only cross-tenant
-- read they need (ids only).
create function app_tenant_ids() returns setof uuid
    language sql stable security definer
    set search_path = public, pg_temp
as $$ select id from tenants order by id $$;

revoke all on function app_tenant_ids() from public;
grant execute on function app_tenant_ids() to estate_app;
