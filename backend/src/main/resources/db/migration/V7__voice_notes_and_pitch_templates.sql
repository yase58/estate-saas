-- Spoken descriptions of projects (#8), and later of listings and inquiries (#9): a recording transcribed
-- locally whose text is appended to the subject's description. Customer voice notes stay interactions (#4).
create table voice_notes (
    id                 uuid primary key,
    tenant_id          uuid        not null references tenants (id),
    subject_type       text        not null check (subject_type in ('PROJECT', 'LISTING', 'INQUIRY')),
    subject_id         uuid        not null,     -- no FK: polymorphic; the subject's feature deletes its notes
    author_user_id     uuid        not null,
    transcript_status  text        not null check (transcript_status in ('PENDING', 'DONE', 'FAILED')),
    transcript_error   text,
    transcript         text        not null default '',
    audio_path         text,
    audio_content_type text,
    audio_size         bigint,
    audio_deleted_at   timestamptz,
    created_at         timestamptz not null default now(),
    updated_at         timestamptz not null default now(),
    foreign key (tenant_id, author_user_id) references users (tenant_id, id)
);
create index voice_notes_tenant_id_idx on voice_notes (tenant_id);
create index voice_notes_subject_idx on voice_notes (tenant_id, subject_type, subject_id, created_at desc);
create index voice_notes_author_idx on voice_notes (tenant_id, author_user_id);
create index voice_notes_audio_retention_idx on voice_notes (tenant_id, created_at) where audio_path is not null;

alter table voice_notes enable row level security;
alter table voice_notes force row level security;
create policy tenant_isolation on voice_notes
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

-- Office-defined pitch text templates with {placeholders} filled from project fields (#8).
create table pitch_templates (
    id         uuid primary key,
    tenant_id  uuid        not null references tenants (id),
    name       text        not null,
    body       text        not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index pitch_templates_tenant_id_idx on pitch_templates (tenant_id);
create unique index pitch_templates_name_uq on pitch_templates (tenant_id, lower(name));

alter table pitch_templates enable row level security;
alter table pitch_templates force row level security;
create policy tenant_isolation on pitch_templates
    using (tenant_id = app_current_tenant())
    with check (tenant_id = app_current_tenant());

grant select, insert, update, delete on voice_notes, pitch_templates to estate_app;

-- Case-insensitive tag match for customer filters and project renames (#7 review). Plain lower(): project names and
-- tags are compared as the office typed them.
create function app_has_tag(tags text[], tag text) returns boolean
    language sql immutable parallel safe
as $$ select exists (select 1 from unnest(tags) t where lower(t) = lower(tag)) $$;
