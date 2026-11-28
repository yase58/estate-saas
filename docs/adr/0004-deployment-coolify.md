# ADR-0004: Deployment on Coolify with a single Docker Compose stack

- Status: Accepted
- Date: 2026-11-28

## Context

The production server runs Coolify. We want one deployable unit, one public origin, and no extra managed services.

## Decision

- The repo-root `docker-compose.yml` is deployed as a Coolify **Docker Compose** resource with three services:
  `postgres`, `backend` (built from `backend/Dockerfile`), `frontend` (built from `frontend/Dockerfile`, nginx).
- Only `frontend` gets a public domain. nginx serves the SPA and proxies `/api/` to `backend:8080`, so the browser
  talks to a single origin (no CORS, cookies/JWT stay simple).
- Persistent data lives in named volumes: `pgdata` (database) and `storage` (audio, images, later the Whisper model).
- Secrets (`POSTGRES_PASSWORD`, `APP_JWT_SECRET`) are set as Coolify environment variables; the compose file refuses
  to start without them.

## Consequences

- Backups: enable Coolify's scheduled backups for the `postgres` service (or a `pg_dump` cron) and back up the
  `storage` volume.
- Deployments rebuild images on the Coolify host; push to `master` can trigger an automatic deploy via the Coolify
  GitHub integration/webhook.

See [docs/deployment.md](../deployment.md) for the step-by-step setup.
