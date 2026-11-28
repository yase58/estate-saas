# ADR-0006: Authentication, sessions and access within an office

- Status: Accepted (implemented in issue #2)
- Date: 2026-11-28

## Decision

- **Login:** email + password (passwords hashed with Spring Security's default `DelegatingPasswordEncoder`, bcrypt/argon2).
  No SMS or social login; no external identity provider.
- **Onboarding (Phase 1):** no public sign-up. A seed/bootstrap step creates the first office and its `TENANT_ADMIN`;
  the admin creates agent accounts. Public sign-up / office creation by `SUPER_ADMIN` comes in Phase 4 (#15).
  Password reset is done by the admin until an SMTP account is configured.
- **Sessions:** short-lived access JWT + refresh token, both in `httpOnly`, `Secure`, `SameSite=Lax` cookies on the
  single origin. The backend validates the access token with the OAuth2 resource-server support (reading it from the
  cookie). CSRF protection stays enabled for cookie-authenticated state-changing requests.
- **Visibility inside an office:**
  - `AGENT` sees and edits only customers (and their interactions/tasks) **assigned to them** (`owner_user_id`).
  - `TENANT_ADMIN` sees everything in the office and can reassign customers between agents.
  - `SUPER_ADMIN` manages tenants; access to tenant business data is explicit and audited (Phase 4/5).
  - This is enforced in the service layer (and covered by tests) on top of tenant isolation (ADR-0003).

## Consequences

- Customer-like tables carry `owner_user_id` in addition to `tenant_id`.
- Every read/write path needs tests for: other tenant → 404, other agent in the same tenant → 404, admin → allowed.
