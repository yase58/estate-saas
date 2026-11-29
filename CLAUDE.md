# CLAUDE.md

Guidance for Claude Code (and other agents) working in this repository.
Product scope and roadmap live in [README.md](README.md); architecture decisions in [docs/adr/](docs/adr/).

## What this is

Multi-tenant real-estate CRM SaaS for Turkish real-estate agents: customers, voice notes (local speech-to-text),
follow-up tasks, projects, listings/inquiries, rule-based matching, and later a shared listing pool between offices.

## Hard rules

1. **Git:** work directly on `master`. After every logical change: commit, then `git push origin master`.
   No feature branches, no PRs. Reference issues in commit messages (`refs #4`, `closes #4`).
   GitHub only hosts the repo and issues: **no GitHub Actions / CI** (Actions is disabled on the repo; do not add
   workflows). Local test runs are the only gate.
2. **No AI / LLM before Phase 6.** Phases 1–5 take structured data from **forms**; matching, scoring and alerts are
   **rule-based**. The only ML component is local speech-to-text (whisper.cpp) inside the backend. Never add calls to
   OpenAI/Anthropic/other LLM APIs unless the issue is in milestone "Phase 6".
3. **Minimal infrastructure:** PostgreSQL + one backend + one frontend. No Redis, Kafka, RabbitMQ, Elasticsearch,
   vector DBs or separate microservices. Queues → JobRunr (Postgres). Search → `pg_trgm`. Files → local disk volume.
4. **Tenant isolation is mandatory.** Every tenant-owned table has `tenant_id` and an RLS policy; every query runs in a
   tenant context. See [ADR-0003](docs/adr/0003-multi-tenancy.md). A cross-tenant data leak is the worst possible bug.
   Inside an office, an `AGENT` only sees customers assigned to them; `TENANT_ADMIN` sees all
   ([ADR-0006](docs/adr/0006-auth-and-access.md)).
5. **Never overwrite user-written text.** Transcripts and imported messages are *appended* with date/source labels.
6. **Language:** code, comments, commits, docs, GitHub issues and replies to the developer in **English** (even when
   the developer writes Turkish). End users are Turkish-only: UI text is **Turkish**, single language, no i18n library.

## Repository layout

```
backend/    Spring Boot 4.1 · Java 25 · Maven (wrapper) — base package tr.com.yavuzduran
frontend/   React 19 · Vite · TypeScript (PWA) — served by nginx in production
docs/       ADRs and deployment guide
.claude/    Skills and agents for this repo
docker-compose.yml   Production stack for Coolify (postgres + backend + frontend)
compose.dev.yaml     Development stack (same services, source bind-mounted)
Makefile             Entry point for all dev commands
```

## Commands

**Everything runs in Docker** — the host JDK/Node versions do not matter. Use the Makefile from the repo root:

| Task | Command |
|---|---|
| Start dev stack (Postgres :5432, API :8080/api, UI :5173, JobRunr dashboard :8000) | `make up` |
| Logs / status / stop | `make logs` · `make ps` · `make down` |
| Backend build + all tests (Testcontainers) | `make backend-test` |
| Frontend lint + type-check + build | `make frontend-check` |
| Everything required before a commit | `make check` |
| Download the small dev speech-to-text model (needed for voice notes in dev) | `make stt-model` |
| Wipe the dev database | `make db-reset` (destroys data — ask first) |
| Run the production compose locally | `POSTGRES_PASSWORD=… APP_DB_PASSWORD=… APP_JWT_SECRET=… make prod-up` |

- Backend runs `spring-boot:run` with devtools in the container; after Java changes, `docker compose -f compose.dev.yaml restart backend`
  (or let the IDE compile into `backend/target/classes` for a devtools restart).
- Frontend runs the Vite dev server with HMR; `/api` is proxied to the backend container.
- Maven/npm caches live in `.cache/` (gitignored). Containers run as the host user, so files stay owned by you.

Before every commit: `make backend-test` for backend changes, `make frontend-check` for frontend changes.

## Backend conventions

- **Package by feature** under `tr.com.yavuzduran`: `customer`, `interaction`, `task`, `project`, `listing`,
  `inquiry`, `matching`, `importing`, `pool`, `briefing`, `push`, `reporting`, `audit`, `platform`,
  `calendar`, `whatsapp`, `tenant`,
  `auth`, `user`, `storage`, `stt`, `common` (plus `voice`, `pitch`, `location`). Inside a feature:
  `XController`, `XService`, `XRepository`, `X` (entity), `dto/` (records). Features talk to each other through
  services, never another feature's repository.
- **REST:** all endpoints under `/api` (servlet context path), resources plural (`/customers/{id}/interactions`).
  DTOs are Java `record`s; entities are never returned from controllers. Validate with Jakarta Validation.
  Errors use RFC 9457 `ProblemDetail`.
- **Persistence:** schema only through Flyway (`src/main/resources/db/migration`, `V{n}__{snake_case}.sql`);
  `ddl-auto=validate`. IDs are UUID. Timestamps `timestamptz`, stored in UTC; business time zone is
  `Europe/Istanbul` (`app.timezone`). Money is `numeric(15,2)`, **TRY only** (no currency column). Phones stored in E.164 (`+90…`)
  via libphonenumber.
- **No Lombok.** Use records for DTOs, plain classes for entities.
- **Background work** (transcription, imports, scheduled reminders) goes through JobRunr, never `new Thread`/`@Async`.
  Enqueue after commit (see `VoiceNoteService`). Nightly cross-office jobs iterate `app_tenant_ids()` and work inside
  each tenant's context (see `AudioRetention`).
- **Files** go through `storage.FileStorage` (always under `{storage}/{tenant_id}/`).
- **Speech-to-text** is behind `stt.SpeechToText`; tests use `FakeSpeechToText` (the test JVM has no whisper/ffmpeg).
- **Tenancy plumbing** (`tenant` package): tenant-owned entities extend `TenantEntity` (`@TenantId`); the tenant is
  bound per request from the access token (`TenantContext`, a `ScopedValue`) and written to the connection as
  `app.tenant_id` on every pool checkout, which the RLS policies read. Background jobs are `TenantJobRequest` +
  `TenantJobHandler`, enqueued with `TenantJobs`. Code that must run before a tenant is known (login, bootstrap)
  uses narrow `SECURITY DEFINER` SQL functions, never a bypass role.
- **Access inside an office:** take `@AuthenticationPrincipal CurrentUser` in controllers and pass it to services;
  services return 404 (`NotFoundException`) for rows the caller may not see.
- **Tests:** JUnit 5 + Testcontainers PostgreSQL, annotate with `@IntegrationTest` and use `Fixtures`
  (offices, users, logged-in cookies, `xsrf()`). The app connects as `estate_app` in tests too, so RLS is real.
  Every tenant-owned feature needs a test proving tenant A cannot read or modify tenant B's rows and, for
  agent-owned rows, that another agent of the same office gets 404.

## Frontend conventions

- Mobile-first; the field agent uses it on a phone. Must work as an installable PWA.
- Talk to the backend only via relative `/api/...` URLs (same origin in dev and prod).
- Stack ([ADR-0005](docs/adr/0005-frontend-stack.md)): Tailwind v4 + **shadcn/ui (radix base)**, TanStack Router,
  TanStack Query, React Hook Form + Zod, API types generated from OpenAPI. Follow the `shadcn` skill rules.
- UI strings in Turkish; dates shown in `Europe/Istanbul`; money always TRY via `Intl.NumberFormat('tr-TR')`.
- Visual direction and tokens: [docs/design.md](docs/design.md). Routes are files in `src/routes/` (`_app` = logged-in
  layout); feature code in `src/features/<feature>/`; call the API only through `api` from `src/api/client.ts`.
- After backend DTO changes: `make backend-test` (exports `openapi.json`), then `make frontend-check` (regenerates types).
- Dev login (bootstrap office): `admin@demo.local` / `admin12345`.
- Avoid async MVC return types (`SseEmitter`, `Callable`, `StreamingResponseBody`): the tenant/auth context is not
  carried to async dispatches.

## Workflow

Use the `work-issue` skill to implement a GitHub issue end to end. Use `db-migration` for schema changes and
`backend-feature` for new backend modules, `frontend-feature` + `frontend-design` for any screen or visual change. Run the `tenant-isolation-reviewer` agent on any change touching
persistence, queries or auth.
