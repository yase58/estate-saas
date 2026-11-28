# ADR-0006: Authentication, sessions and access within an office

- Status: Accepted (implemented in issue #2)
- Date: 2026-11-28

## Decision

- **Login:** email + password (passwords hashed with Spring Security's default `DelegatingPasswordEncoder`, bcrypt/argon2).
  No SMS or social login; no external identity provider.
- **Onboarding (Phase 1):** no public sign-up. A seed/bootstrap step creates the first office and its `TENANT_ADMIN`;
  the admin creates agent accounts. Public sign-up / office creation by `SUPER_ADMIN` comes in Phase 4 (#15).
  Password reset is done by the admin until an SMTP account is configured.
- **Sessions:** access JWT (HS256, 10 min, cookie `estate_at`, path `/api`) + refresh JWT (30 days, cookie
  `estate_rt`, path `/api/auth`), both `httpOnly`, `Secure` (off only in dev), `SameSite=Lax`. Refresh tokens are
  stored server-side, rotated on every use with an atomic compare-and-set; reusing a rotated token revokes all of
  the user's sessions. Password reset, role change and deactivation revoke the user's refresh tokens.
- **Token validation** is a small custom filter (`CookieAuthenticationFilter`), *not* the OAuth2 resource-server DSL:
  that DSL turns CSRF off for every request carrying a bearer token, which is unsafe when the token is a cookie.
- **CSRF:** double-submit cookie. `XSRF-TOKEN` (readable by JS, path `/`) is echoed in the `X-XSRF-TOKEN` header on
  every state-changing request, including login/refresh/logout. The SPA calls `GET /api/auth/csrf` once to get it.
- **Visibility inside an office:**
  - `AGENT` sees and edits only customers (and their interactions/tasks) **assigned to them** (`owner_user_id`).
  - `TENANT_ADMIN` sees everything in the office and can reassign customers between agents.
  - `SUPER_ADMIN` manages tenants; access to tenant business data is explicit and audited (Phase 4/5). Office
    admins can neither see nor manage `SUPER_ADMIN` accounts, and an office always keeps one active `TENANT_ADMIN`.
  - This is enforced in the service layer (and covered by tests) on top of tenant isolation (ADR-0003).

## Consequences

- Customer-like tables carry `owner_user_id` in addition to `tenant_id`.
- Every read/write path needs tests for: other tenant → 404, other agent in the same tenant → 404, admin → allowed.

## Known trade-offs

- Emails are unique platform-wide (login is by email alone), so creating a user with an email that exists in
  another office returns 409; this reveals that the address has an account somewhere.
- Role/active changes reach already-issued access tokens only when they expire (≤ 10 min).
- The backend container holds the schema-owner password for Flyway; moving migrations to a one-shot step is a
  later hardening item.
