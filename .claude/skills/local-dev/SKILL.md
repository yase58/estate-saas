---
name: local-dev
description: Start, stop and check the Docker-based development environment (Postgres, Spring Boot backend, Vite frontend) and the production-like Docker Compose stack. Use when asked to run the app, reproduce a bug locally, or verify a change in the running app.
---

# Local development (all in Docker)

Only Docker is required. Host JDK/Node versions are irrelevant. All commands from the repo root.

## Dev stack

`make up` starts `compose.dev.yaml`:

| Service | URL | Notes |
|---|---|---|
| postgres | `localhost:5432` | db/user/password `estate`, volume `estate-dev_pgdata` |
| backend | `http://localhost:8080/api` | `spring-boot:run -Dspring-boot.run.profiles=dev`, devtools |
| JobRunr dashboard | `http://localhost:8000` | dev profile only |
| frontend | `http://localhost:5173` | Vite HMR, proxies `/api` → backend |

Wait for readiness: `curl -sf localhost:8080/api/actuator/health` (first start downloads Maven deps, ~1–2 min).

- Logs: `make logs` or `docker compose -f compose.dev.yaml logs -f backend`
- Restart backend after Java changes: `docker compose -f compose.dev.yaml restart backend`
- New npm dependency: run `npm install <pkg>` inside the frontend container
  (`docker compose -f compose.dev.yaml exec frontend npm install <pkg>`) so the lockfile is produced by Node 24.
- Stop: `make down`. Wipe data: `make db-reset` — destroys all local data; confirm with the user first.

## Verification before commit

- `make backend-test` — `./mvnw verify` in a JDK 25 container with Testcontainers.
- `make frontend-check` — `npm run lint && npm run build` in a Node 24 container.

## Production-like stack

`POSTGRES_PASSWORD=dev APP_JWT_SECRET=$(openssl rand -base64 32) make prod-up`
The frontend container listens on port 80 inside the compose network; use a temporary, uncommitted
`ports: ["8081:80"]` override to reach it from the host.
