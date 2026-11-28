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
5. **Never overwrite user-written text.** Transcripts and imported messages are *appended* with date/source labels.
6. **Language:** code, comments, commits, docs and GitHub issues in **English**. User-facing UI text in **Turkish**.

## Repository layout

```
backend/    Spring Boot 4.1 · Java 25 · Maven (wrapper) — base package tr.com.yavuzduran
frontend/   React 19 · Vite · TypeScript (PWA) — served by nginx in production
docs/       ADRs and deployment guide
.claude/    Skills and agents for this repo
docker-compose.yml   Production stack for Coolify (postgres + backend + frontend)
```

## Commands

Backend (run from `backend/`; requires JDK 25 and Docker):

| Task | Command |
|---|---|
| Run (dev, auto-starts Postgres from `compose.yaml`) | `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` |
| Run with throwaway Testcontainers DB | `./mvnw spring-boot:test-run` |
| Build + all tests | `./mvnw -B verify` |
| Single test | `./mvnw -B test -Dtest=ClassName#method` |

If the local JDK is older than 25, run Maven in Docker:
`docker run --rm -v "$PWD":/w -w /w -v /var/run/docker.sock:/var/run/docker.sock -v estate-m2:/root/.m2 -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal --add-host=host.docker.internal:host-gateway eclipse-temurin:25-jdk ./mvnw -B verify`
(then `docker run --rm -v "$PWD":/w alpine chown -R $(id -u):$(id -g) /w/target` to fix ownership).

Frontend (run from `frontend/`):

| Task | Command |
|---|---|
| Install | `npm install` |
| Dev server (proxies `/api` → `localhost:8080`) | `npm run dev` |
| Lint | `npm run lint` |
| Type-check + build | `npm run build` |

Before every commit: `./mvnw -B verify` for backend changes, `npm run lint && npm run build` for frontend changes.

## Backend conventions

- **Package by feature** under `tr.com.yavuzduran`: `customer`, `interaction`, `task`, `project`, `listing`,
  `inquiry`, `matching`, `importing`, `tenant`, `auth`, `storage`, `stt`, `common`. Inside a feature:
  `XController`, `XService`, `XRepository`, `X` (entity), `dto/` (records). Features talk to each other through
  services, never another feature's repository.
- **REST:** all endpoints under `/api` (servlet context path), resources plural (`/customers/{id}/interactions`).
  DTOs are Java `record`s; entities are never returned from controllers. Validate with Jakarta Validation.
  Errors use RFC 9457 `ProblemDetail`.
- **Persistence:** schema only through Flyway (`src/main/resources/db/migration`, `V{n}__{snake_case}.sql`);
  `ddl-auto=validate`. IDs are UUID. Timestamps `timestamptz`, stored in UTC; business time zone is
  `Europe/Istanbul` (`app.timezone`). Money is `numeric(15,2)` + `currency char(3)`. Phones stored in E.164 (`+90…`)
  via libphonenumber.
- **No Lombok.** Use records for DTOs, plain classes for entities.
- **Background work** (transcription, imports, scheduled reminders) goes through JobRunr, never `new Thread`/`@Async`.
- **Tests:** JUnit 5 + Testcontainers PostgreSQL (`TestcontainersConfiguration`). Every tenant-owned feature needs
  a test proving tenant A cannot read or modify tenant B's rows.

## Frontend conventions

- Mobile-first; the field agent uses it on a phone. Must work as an installable PWA.
- Talk to the backend only via relative `/api/...` URLs (same origin in dev and prod).
- UI strings in Turkish; dates shown in `Europe/Istanbul`; currency formatted with `Intl.NumberFormat('tr-TR')`.

## Workflow

Use the `work-issue` skill to implement a GitHub issue end to end. Use `db-migration` for schema changes and
`backend-feature` for new backend modules. Run the `tenant-isolation-reviewer` agent on any change touching
persistence, queries or auth.
