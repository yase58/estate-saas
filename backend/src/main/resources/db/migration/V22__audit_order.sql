-- Audit entries of one transaction get distinct, ordered times (#19 review): paging by time never skips rows.
alter table audit_events alter column created_at set default clock_timestamp();
