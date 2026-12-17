# ADR-027: Microfrontends — React-only independent builds vs Module Federation + Vue 3

- **Status:** Proposed
- **Date:** 2026-12-01
- **Jira:** FTW-67, FTW-90

## Context
`ADR-014` defines three independently built and deployed frontends (Astro landing page, React fleet app, React customer page), whereas `FTW-67` introduces Module Federation and `FTW-90` introduces Vue 3 for an admin panel.

## Options
1. Keep `ADR-014` independent React/Astro apps (`apps/landing`, `apps/fleet`, `apps/customer`).
2. Adopt Module Federation and Vue 3 for the admin panel.

## Decision
Option 1 (Proposed): keep independent builds (`apps/landing`, `apps/fleet`, `apps/customer`) as defined in `ADR-014`, and update `FTW-67` / `FTW-90` if course requirement #4 does not mandate Module Federation.

## Consequences
- **Good:** Avoids multi-framework overhead and keeps a single React design system (`packages/ui`).
- **Bad:** Still Proposed (pending team approval); requires confirming with the course requirements whether Module Federation is needed.
