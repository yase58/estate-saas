# Deployment (Coolify)

The whole stack (PostgreSQL, backend, frontend) is deployed from the repo-root
[`docker-compose.yml`](../docker-compose.yml). Background: [ADR-0004](adr/0004-deployment-coolify.md).

## First-time setup

1. In Coolify: **Project → New Resource → Docker Compose** (from a Git repository).
   - Repository: this GitHub repo, branch `master`.
   - Compose file location: `/docker-compose.yml`.
2. **Environment variables** (Coolify detects them from the compose file):
   | Variable | Value |
   |---|---|
   | `POSTGRES_PASSWORD` | strong random password (schema owner; used only by Flyway) |
   | `APP_DB_PASSWORD` | another strong random password, no quotes (restricted `estate_app` role the app connects as) |
   | `APP_JWT_SECRET` | `openssl rand -base64 32` |
   | `APP_BOOTSTRAP_OFFICE_NAME`, `APP_BOOTSTRAP_ADMIN_EMAIL`, `APP_BOOTSTRAP_ADMIN_PASSWORD` | first office and its admin, created once on the first start (password ≥ 8 chars; change it after the first login) |
   | `POSTGRES_DB`, `POSTGRES_USER` | optional, default `estate` |
3. **Domain:** set the public domain (e.g. `https://crm.example.com`) on the **frontend** service only, port `80`.
   Coolify's proxy handles TLS. Do not expose `backend` or `postgres`.
4. **Health check** (backend): `GET /api/actuator/health` on port `8080`.
5. **Backups:** enable scheduled backups for the `postgres` service; also back up the `storage` volume
   (audio recordings and images). The `models` volume holds the speech-to-text model only (re-downloadable).
6. **Speech-to-text:** the first voice note downloads `ggml-large-v3-turbo-q5_0.bin` (~550 MB) into the `models`
   volume, so it takes a few minutes. Plan ~2 GB RAM for a transcription on top of the JVM. Tune
   `APP_STT_THREADS` (default 6) to the server's cores.
7. **Auto deploy:** enable the GitHub webhook / auto-deploy on push to `master`.

## Local smoke test of the production images

```
POSTGRES_PASSWORD=dev APP_DB_PASSWORD=dev-app APP_JWT_SECRET=$(openssl rand -base64 32) \
  APP_BOOTSTRAP_OFFICE_NAME="Deneme" APP_BOOTSTRAP_ADMIN_EMAIL=admin@example.com APP_BOOTSTRAP_ADMIN_PASSWORD=admin12345 \
  docker compose up --build
```

## Notes

- The backend runs with `SPRING_PROFILES_ACTIVE=prod` (default in the compose file).
- Database migrations run automatically at backend startup (Flyway, as `POSTGRES_USER`). The first migration
  creates the `estate_app` role (non-superuser, `NOBYPASSRLS`) and sets its password from `APP_DB_PASSWORD`;
  changing `APP_DB_PASSWORD` later requires `alter role estate_app password '...'` by hand.
- Upload limit is 60 MB (nginx `client_max_body_size`, Spring multipart settings).
