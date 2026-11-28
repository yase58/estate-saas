---
name: frontend-feature
description: Build a screen or component in the React + Vite + TypeScript PWA (mobile-first, Turkish UI, same-origin /api). Use when adding or changing frontend pages, forms or the voice-recording UI.
---

# Frontend feature

## Principles

- **Mobile-first.** The primary user is a field agent on a phone: large touch targets, one-hand use, the
  record/quick-note action reachable in one tap from anywhere.
- **Turkish UI text**, English code identifiers. Dates in `Europe/Istanbul` (`Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul' })`),
  money (always TRY) with `Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' })`.
- **API calls** only through relative `/api/...` paths (Vite proxies in dev, nginx in prod). Keep request/response
  types next to the API client; mirror the backend DTO records exactly.
- **Forms** are the source of structured data in Phases 1–5 (no AI extraction). Validate on the client for UX, but
  the backend is authoritative.
- **Voice recording:** `MediaRecorder` → upload the blob as `multipart/form-data` → show the interaction as
  "transcribing…" and poll until the backend reports `DONE`/`FAILED`. Allow editing the transcript afterwards.
- Never show or cache another tenant's data; clear client state on logout.

## Before committing

`make frontend-check` must pass. Then commit + push (`refs #N`).

## Stack (ADR-0005)

- **shadcn/ui, radix base** — follow the `shadcn` skill's critical rules (semantic tokens, `FieldGroup`/`Field`,
  `gap-*` not `space-*`, `asChild`, sonner). Add components with `npx shadcn@latest add <name> --cwd frontend`.
- **Visual design** — use the `frontend-design` skill for direction; the approved tokens live in the global CSS file.
  Light + dark via tokens only.
- **Routing** — TanStack Router, file-based routes in `src/routes/`.
- **Server state** — TanStack Query; one query-key factory per feature; no fetching in `useEffect`.
- **Forms** — React Hook Form + Zod schemas; map server `ProblemDetail` field errors onto the form.
- **API types** — import from the generated OpenAPI types; never hand-write DTO types. Regenerate after backend
  DTO changes.
