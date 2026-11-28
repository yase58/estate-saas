# ADR-0001: Technology stack

- Status: Accepted
- Date: 2026-11-28

## Context

Small team, the main developer writes Java. The product needs multi-tenancy, role-based auth, background jobs
(speech-to-text, imports, scheduled reminders), file uploads, Excel/CSV/vCard handling and later reporting.
Infrastructure must stay minimal: one database, one backend, one frontend.

## Decision

| Concern | Choice |
|---|---|
| Database | PostgreSQL 18 |
| Backend | Java 25, Spring Boot 4.1, Maven (wrapper), modular monolith, base package `tr.com.yavuzduran` |
| Persistence | Spring Data JPA (Hibernate 7) + Flyway, `ddl-auto=validate` |
| Auth | Spring Security, self-issued JWT validated with the OAuth2 resource-server support |
| Background jobs | JobRunr (stores jobs in PostgreSQL) |
| Speech-to-text | whisper.cpp CLI + ffmpeg in the backend image, run as child processes by a JobRunr job (see ADR-0002) |
| Frontend | React 19 + Vite + TypeScript, installable PWA, served by nginx — details in ADR-0005 |
| Tests | JUnit 5 + Testcontainers PostgreSQL |
| Helpers | libphonenumber, Apache POI, OpenCSV, ez-vcard (added when the relevant issue starts) |

Spring Boot is pinned to 4.1.x because the JobRunr starter does not yet support 4.2. Upgrade both together.

## Consequences

- No Redis/Kafka/Elasticsearch/vector DB: queues, search (`pg_trgm`) and locking all live in PostgreSQL.
- Frontend and backend do not share types automatically; DTOs must be mirrored (an OpenAPI generator can be added
  later if drift becomes a problem).
- Memory footprint of the JVM (~300–500 MB) is acceptable on a single Coolify host.
