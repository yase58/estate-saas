# ADR-0005: Frontend stack and UI direction

- Status: Accepted
- Date: 2026-11-28

## Decision

| Concern | Choice |
|---|---|
| Build | Vite + React 19 + TypeScript, npm |
| Styling | Tailwind CSS v4 |
| Components | **shadcn/ui** with the **Radix** primitives base (`asChild`, `sonner` toasts), components owned in `frontend/src/components/ui` |
| Routing | **TanStack Router** (file-based, type-safe routes and search params) |
| Server state | **TanStack Query** |
| Forms | **React Hook Form + Zod** (shadcn `Field` components) |
| API types | `OpenApiExportTest` writes `frontend/openapi.json` on every backend test run; `npm run api:types` (part of `make frontend-check`) generates `src/api/schema.d.ts` with `openapi-typescript` (run via `npx` with TypeScript 5, since TS 7 has no JS compiler API). Calls go through the typed `openapi-fetch` client in `src/api/client.ts`, which adds the CSRF header and refreshes an expired session once |
| Icons | Whatever `components.json` `iconLibrary` says (lucide by default) |
| PWA | Installable, `vite-plugin-pwa` when the first PWA issue starts |

## UI direction

- **Phone first.** Primary user is a field agent on a phone; desktop gets wider layouts of the same screens.
- **Turkish only**, single language; no i18n library.
- **Light + dark theme**, following the system setting, via shadcn semantic tokens (no raw `dark:` colors).
- **Distinctive, modern look:** before the first screens, propose a design direction (palette, type, layout) with the
  `frontend-design` skill, get approval, then encode it as shadcn tokens with the `shadcn` skill
  (`design-system.md`). Working product name is a placeholder until the owner picks one.
  → Done: [docs/design.md](../design.md) ("Zeytin & kireç").
- Money is always TRY, formatted with `Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' })`.
