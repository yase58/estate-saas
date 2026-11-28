# Design direction: "Zeytin & kireç" (olive & limewash)

Chosen 2026-11-28 (owner delegated the decision). Encoded as shadcn tokens in
[`frontend/src/index.css`](../frontend/src/index.css). Change the tokens there, not in components.

## Brief

Turkish real-estate agents, mostly on a phone in the field, often in sunlight, between calls. The app must feel
calm and trustworthy (it holds their customers), and fast to scan.

## Palette

| Token | Light | Dark | Use |
|---|---|---|---|
| background | `#f4f6f2` limewashed stone | `#0f1513` | page |
| card | `#ffffff` | `#161e1b` | lists, dialogs |
| foreground | `#17221d` green ink | `#e6ebe7` | text |
| primary | `#2d5e4d` pine-olive | `#7dbfa5` | primary actions, active nav, brand mark |
| muted-foreground | `#586760` | `#93a39a` | secondary text |
| destructive | `#b8402b` | `#e0735e` | delete/deactivate |

Customer temperature has its own functional scale (`bg-temp-*`, `text-temp-*`): cold `#3b6ea8`, warm `#b97c12`,
hot `#c2452d`, positive `#2f8a57`, passive `#7c857f` (lighter variants in dark mode). These colors carry meaning:
use them only for temperature.

## Type

- **Bricolage Grotesque** (variable) for headings and the wordmark: `font-heading`, applied to `h1–h3`.
- **Figtree** (variable) for everything else: `font-sans`.
- Both are self-hosted via `@fontsource-variable` (no external font CDN) and cover Turkish glyphs.

## Layout

- Phone: sticky top bar (wordmark, account menu) + bottom tab bar; content in one column; tap targets ≥ 44 px.
- Desktop (`md:`): left rail with the same items; content max width 4xl.
- Pages use `<Page title action>`; lists are a single bordered card with dividers (not a grid of cards).
- Light/dark follows the system (`next-themes`, `defaultTheme="system"`).

## Rules

- The one bold element per screen is the customer's heat score (`HeatScore`: number in the display face, tinted by
  temperature, with a 0–100 bar) plus the temperature edge on list rows; everything else stays quiet.
- Copy is Turkish, sentence case, plain verbs ("Kişi ekle" → toast "… ekibe eklendi").
- Errors say what happened and what to do; they come from the backend's `ProblemDetail.detail` when available.
- Working product name **Portföy** is a placeholder (`APP_NAME` in `src/components/brand.tsx`).
