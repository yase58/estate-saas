---
name: local-dev
description: Start, stop and check the local development environment (Postgres via Docker, Spring Boot backend, Vite frontend) and the production-like Docker Compose stack. Use when asked to run the app, reproduce a bug locally, or verify a change in the running app.
---

# Local development

## Prerequisites

- Docker running (Postgres for dev and Testcontainers for tests).
- JDK 25 for the backend. If `java -version` is older, use the Docker Maven command from CLAUDE.md.
- Node 24 for the frontend.

## Dev mode (hot reload)

1. Backend — from `backend/`:
   `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
   Spring Boot starts `compose.yaml` (Postgres 18 on `localhost:5432`, db/user/password `estate`), runs Flyway, and
   serves the API at `http://localhost:8080/api`. Health: `curl localhost:8080/api/actuator/health`.
   The `dev` profile enables the JobRunr dashboard at `http://localhost:8000`.
2. Frontend — from `frontend/`: `npm run dev` → `http://localhost:5173` (proxies `/api` to the backend).

Run long-lived processes in the background and stop them when done.

## Production-like stack

From the repo root:
```
POSTGRES_PASSWORD=dev APP_JWT_SECRET=$(openssl rand -base64 32) docker compose up --build
```
The frontend container listens on port 80 inside the network; add a temporary `ports: ["8081:80"]` override (do not
commit it) or use `docker compose port frontend 80` to reach it.

## Reset the dev database

`docker compose -f backend/compose.yaml down -v` — destroys all local data; confirm with the user first.
