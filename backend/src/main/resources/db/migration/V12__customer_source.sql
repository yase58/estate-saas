-- Where a customer came from (contact import, referral, portal …), set by the agent or by an import (#12).
alter table customers add column source text;
