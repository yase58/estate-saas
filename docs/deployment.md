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
   | `POSTGRES_PASSWORD` | strong random password |
   | `APP_JWT_SECRET` | `openssl rand -base64 32` |
   | `POSTGRES_DB`, `POSTGRES_USER` | optional, default `estate` |
3. **Domain:** set the public domain (e.g. `https://crm.example.com`) on the **frontend** service only, port `80`.
   Coolify's proxy handles TLS. Do not expose `backend` or `postgres`.
4. **Health check** (backend): `GET /api/actuator/health` on port `8080`.
5. **Backups:** enable scheduled backups for the `postgres` service; also back up the `storage` volume
   (audio recordings and images).
6. **Auto deploy:** enable the GitHub webhook / auto-deploy on push to `master`.

## Local smoke test of the production images

```
POSTGRES_PASSWORD=dev APP_JWT_SECRET=$(openssl rand -base64 32) docker compose up --build
```

## Notes

- The backend runs with `SPRING_PROFILES_ACTIVE=prod` (default in the compose file).
- Database migrations run automatically at backend startup (Flyway).
- Upload limit is 60 MB (nginx `client_max_body_size`, Spring multipart settings).
