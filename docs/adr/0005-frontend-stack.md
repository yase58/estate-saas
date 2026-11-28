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
| API types | Generated from the backend's OpenAPI document (springdoc) with `openapi-typescript`; the generated file is committed and regenerated whenever DTOs change |
| Icons | Whatever `components.json` `iconLibrary` says (lucide by default) |
| PWA | Installable, `vite-plugin-pwa` when the first PWA issue starts |

## UI direction

- **Phone first.** Primary user is a field agent on a phone; desktop gets wider layouts of the same screens.
- **Turkish only**, single language; no i18n library.
- **Light + dark theme**, following the system setting, via shadcn semantic tokens (no raw `dark:` colors).
- **Distinctive, modern look:** before the first screens, propose a design direction (palette, type, layout) with the
  `frontend-design` skill, get approval, then encode it as shadcn tokens with the `shadcn` skill
  (`design-system.md`). Working product name is a placeholder until the owner picks one.
- Money is always TRY, formatted with `Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY' })`.
