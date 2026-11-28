---
name: frontend-feature
description: Build a screen or component in the React + Vite + TypeScript PWA (mobile-first, Turkish UI, same-origin /api). Use when adding or changing frontend pages, forms or the voice-recording UI.
---

# Frontend feature

## Principles

- **Mobile-first.** The primary user is a field agent on a phone: large touch targets, one-hand use, the
  record/quick-note action reachable in one tap from anywhere.
- **Turkish UI text**, English code identifiers. Dates in `Europe/Istanbul` (`Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul' })`),
  money with `Intl.NumberFormat('tr-TR', { style: 'currency', currency })`.
- **API calls** only through relative `/api/...` paths (Vite proxies in dev, nginx in prod). Keep request/response
  types next to the API client; mirror the backend DTO records exactly.
- **Forms** are the source of structured data in Phases 1–5 (no AI extraction). Validate on the client for UX, but
  the backend is authoritative.
- **Voice recording:** `MediaRecorder` → upload the blob as `multipart/form-data` → show the interaction as
  "transcribing…" and poll until the backend reports `DONE`/`FAILED`. Allow editing the transcript afterwards.
- Never show or cache another tenant's data; clear client state on logout.

## Before committing

From `frontend/`: `npm run lint && npm run build` must pass. Then commit + push (`refs #N`).

## Not decided yet (ask the user before introducing)

Router, data-fetching library, UI component kit, form library, PWA plugin. Propose one option with a short reason,
and record the choice in `docs/adr/` once agreed.
