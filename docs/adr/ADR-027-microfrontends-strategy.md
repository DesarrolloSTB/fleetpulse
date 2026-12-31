# ADR-027: Microfrontends — React-only independent builds vs Module Federation + Vue 3

- **Status:** Accepted
- **Date:** 2026-12-25 (proposed on 2026-12-01)
- **Jira:** FTW-67, FTW-90, FTW-337

## Context
The course asks for microfrontends (requirement #4) and names React for the frontend (requirement #2). `ADR-014` defines three independent web apps. `FTW-90` planned a fourth one for the Users screen, with Module Federation and Vue 3. Neither of the two is a requirement of the course.

## Options
1. Keep the three independent apps of `ADR-014`: `apps/landing` (Astro), `apps/web` (React) and `apps/customer` (React).
2. Add Module Federation and a Vue 3 remote for the Users screen.

## Decision
Option 1. Each app has its own build, its own image and its own container, so one can be published without the others. The Users screen stays in React and `FTW-90` is not done.

**Update of 2026-12-31 (FTW-337):** `apps/web` and `apps/customer` can also be served from one S3 bucket per environment, each one from its own folder (`app/` and `track/`) and published alone. Caddy reads the bucket, because the Learner Lab blocks CloudFront. The containers stay as the way back. The landing stays in its container, because Astro reads Strapi on each visit. See [FTW-337](../specs/FTW-337.md).

## Consequences
- **Good:** One framework to learn, test and explain, and one design system (`packages/ui`).
- **Bad:** The apps are joined by links and not inside one screen. If the course asks for a section loaded inside the app, it is a new task, in React.
