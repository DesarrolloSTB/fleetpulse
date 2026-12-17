# ADR-006: Landing page (headless CMS for the landing page)

- **Status:** Accepted (provider closed with Strapi 5 in FTW-58)
- **Date:** 2026-11-27 (provider decided 2026-12-08)

## Context
The landing page texts and images should change without a new deploy. Course requirement #6
asks for AWS and a PaaS (Contentful, Strapi or Supabase), and requirement #22 asks for Astro.
Each environment (QA and PROD) needs its own content, so a change in QA never reaches PROD.

## Options
1. Texts inside the Astro code.
2. Strapi 5, self-hosted as one more container in each environment.
3. Contentful (SaaS), with one space or environment per stage.

## Decision
Astro with a headless CMS (Jamstack). The CMS is **Strapi 5**, self-hosted in a container:
`apps/cms`, with its own `Dockerfile` (published by `deploy.yml` like the Java
services) and its own PostgreSQL database `fleetpulse_cms` in each environment.

Why Strapi and not Contentful:
- The architecture already used it: 4.2 C4 Containers, `infra/compose.*.yaml` (port 1337) and
  the FTW-25 spike (`docs/spikes/ftw-25/astro-cms`).
- Free and open source; no plan limits on content types or environments.
- QA and PROD are separate by design: two instances, two databases, two admin users.
- The content types live in the repository as JSON (`src/api/*/content-types`), so they are
  reviewed in PRs like code.

## Consequences
- **Good:** people without code access edit the content in the admin panel, Astro keeps fast
  pages, the content model is versioned, and each environment has its own content.
- **Bad:** one more service to run, update and back up (uploads volume and `fleetpulse_cms`).
  The admin panel (`/admin`) must be protected at the edge (FTW-49). Content is not copied
  from QA to PROD automatically: both start from the same seed (`data/seed.json`).
