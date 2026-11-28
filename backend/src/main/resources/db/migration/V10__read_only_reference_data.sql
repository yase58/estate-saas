-- V1's default privileges gave estate_app full DML on every new table; the shared location reference data
-- (no tenant, no RLS) must be read-only for the application (#9 review).
revoke insert, update, delete, truncate on provinces, districts from estate_app;
