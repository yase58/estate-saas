-- WhatsApp chat import (#13): who wrote an imported message, and a content key so re-importing the same chat
-- adds nothing twice.
alter table interactions
    add column external_sender text,
    add column external_key    text;

create unique index interactions_external_key_uq on interactions (tenant_id, customer_id, external_key)
    where external_key is not null;
