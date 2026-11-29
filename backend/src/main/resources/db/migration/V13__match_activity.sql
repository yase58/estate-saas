-- A match the agent already acted on (contacted / dismissed) is kept inactive when the pair stops matching, so
-- its follow-up state comes back with it (#11 review).
alter table matches add column active boolean not null default true;
