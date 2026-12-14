# FTW-45: Public landing page with Astro and the headless CMS

| Field | Value |
| --- | --- |
| Jira | [FTW-45](https://brunosapedro123.atlassian.net/browse/FTW-45) |
| Owner | Daniel Tumbaco (Frontend) |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | #6 Landing page and #22 Astro (Confluence 1.3 Scope and technology checklist) |
| Product requirement | none (public landing page, Confluence 3.1) |
| Branch | `feature/FTW-45-astro-landing` |

## 1. Context

FleetPulse needs a public website, separate from the React app, that presents the product,
shows the plans and sends people to the app or to the Android APK. The design is the Figma file
*Landing – Web 1440* and its mobile version (FTW-19, Confluence 3.1 Landing page). The texts
live in the Strapi 5 CMS of FTW-58 (`apps/cms`, 12 content types, ADR-006).
Before this task `apps/landing` was a placeholder page.

Caddy already sends every request that is not `/api`, `/ws`, `/app` or `/auth` to
`landing:4321`, and `infra/compose.qa.yaml` / `compose.prod.yaml` already have a `landing`
service (profile `web`) with `CMS_URL=http://cms:1337`.

Depends on: FTW-19 (Figma), FTW-26 / FTW-58 (CMS and content models), ADR-006, Confluence 3.1,
4.2 C4 Containers, 6.1 Containers.

## 2. Requirement

- **Course requirement:** #6 and #22: a public landing page built with Astro whose content
  comes from a headless CMS.
- **In scope:**
  - Astro 5 project in `apps/landing` with **server output** (`@astrojs/node`,
    standalone). Each visit reads the CMS, with an in-memory cache of `CMS_CACHE_SECONDS`
    (default 60 s). So an editor's change is live in at most one minute, **without a new deploy**
    (Jira definition of done).
  - Home page with every section of the Figma web design: header, hero, problems and
    solutions, features, who it is for, platforms, plans, GPS options, contact, final call to
    action and footer. Also the FAQ of the CMS and the legal pages (`/legal/<slug>`).
  - Every visible text comes from the CMS (rule of FTW-58). The only fixed content is the
    decorative product picture of the hero (sample plates and times); an editor can replace it
    with `hero.image`.
  - *Sign in* opens the app (`site-setting.signInUrl`, default `/app/`, served by Caddy in QA and
    PROD); *Download* goes to the APK (`site-setting.androidDownloadUrl` / hero secondary CTA).
    In local development `APP_URL` sends the `/app/...` links to the fleet dev server.
  - *Choose plan* opens the app with `?plan=<slug>`. The plans page, checkout and billing portal
    inside the app are FTW-83.
  - If the CMS is down, the page still answers 200 with a notice, and uses the last answer in
    memory when it has one (stale on error).
  - `/healthz` for the container health check.
  - Dockerfile, so `deploy.yml` publishes `fleetpulsefrontend:landing-app-qa` / `-prod`.
- **Out of scope:**
  - Turning on the `web` profile, `CMS_IMAGE` and `LANDING_IMAGE` on the AWS instances
    (Terraform, Bruno, FTW-48 / FTW-123).
  - Domain and HTTPS (FTW-49).
  - A contact API: the form opens the visitor's mail app (`mailto:` the CMS contact email).
  - Theme toggle (dark mode) of the Figma header, blog pages, i18n.
  - PO acceptance record (FTW-58, after this task is live in QA and PROD).

## 3. Contract

- **UI:** Figma *Landing – Web 1440* (`WMIgws98vmjfrWEWpXaGBB`, node `10:2`) and mobile.
  Design tokens (colors, Inter / Sora, shadows) are in `src/styles/global.css`.

| Route | What it shows | Status codes |
| --- | --- | --- |
| `/` | Home page, all sections from the CMS | 200 (also when the CMS is down, with a notice) |
| `/legal/<slug>` | Legal page from `legal-page` | 200, 404 unknown slug, 503 CMS down |
| `/healthz` | `{"status":"UP"}` (does not call the CMS) | 200 |

- **CMS calls (Strapi 5 REST, public read-only role):** `GET /api/site-setting` (deep populate
  of menu, form fields and footer columns), `/api/hero?populate=*`,
  `/api/landing-page?populate=*`, and the collections `problem-solutions`, `features`,
  `audiences`, `platforms`, `plans` (`populate[features]`), `gps-options`, `faqs`, all with
  `sort=order:asc`. Legal page: `/api/legal-pages?filters[slug][$eq]=<slug>`.
- **Environment variables:**

| Variable | Default | Meaning |
| --- | --- | --- |
| `CMS_URL` | `http://localhost:1337` (image: `http://cms:1337`) | Strapi base URL |
| `CMS_API_TOKEN` | empty | Optional read-only token |
| `CMS_CACHE_SECONDS` | `60` | Cache time; `0` = no cache |
| `HOST` / `PORT` | `0.0.0.0` / `4321` | Node server |
| `APP_URL` | empty | Local only: CMS links to `/app/...` go to this URL (for example `http://localhost:5173/app/`). Empty in QA and PROD |
| `APK_URL` | GitHub Releases | Used only when the CMS has no APK link |

- **Image:** `apps/landing/Dockerfile` (Node 24 alpine, non-root, health check).
  `deploy.yml` finds it automatically and pushes `fleetpulsefrontend:landing-app-<env>`.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The CMS runs with its seed | A visitor opens `/` | Every section of the Figma web design is shown with the CMS texts |
| 2 | The page is open | An editor changes the hero title in Strapi and the visitor reloads after `CMS_CACHE_SECONDS` | The new title is shown, with no new build or deploy |
| 3 | The page is open | The visitor clicks *Sign in* or *Choose plan* | The app opens (`/app/`, or `APP_URL` in local development) |
| 4 | The page is open | The visitor clicks *Download the Android app* | The APK download page (GitHub Release) opens |
| 5 | The CMS is stopped | A visitor opens `/` | The page answers 200 with a notice and does not crash |
| 6 | A phone (390 px wide) | The visitor opens `/` | The layout is one column and the menu opens from the button |
| 7 | The image is built | `docker run` with `CMS_URL` | `/healthz` answers UP and `/` shows the CMS content |
| 8 | `web` profile on in QA and PROD | A visitor opens the public URL | The landing is public (needs Terraform, see section 8) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | CMS client (config, token, cache, stale on error, errors), content loader (all 10 calls, partial failure, legal page), prices, links (`APP_URL` set and empty), blocks to HTML (escaping) | Vitest (23 tests, fake Strapi built from `apps/cms/data/seed.json`) | CI on every PR |
| Build | `astro sync` + `tsc --noEmit`, `astro build` | pnpm / turbo | CI on every PR |
| Manual | Criteria 1-7 on the PC with Strapi on :1337 | Browser, Docker | Local |
| Manual | Criterion 8 and PO checklist (FTW-58) | Browser | QA and PROD |

## 6. Observability (ODD)

- Each failed CMS call is logged as `[landing] CMS <type>: <reason>` (container logs).
- `/healthz` is the Docker health check; it does not depend on the CMS on purpose.
- The visible notice on the page shows that the CMS did not answer.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, `deploy.yml` publishes
  `landing-app-qa`. With the `web` profile on and `LANDING_IMAGE` / `CMS_IMAGE` set in the
  QA instance, open the QA URL, check criteria 1-5 and change one text in the QA CMS.
- **Promotion to production:** in the weekly `test` → `main` PR (Confluence 6.1).
- **Configuration per environment:** same image; only `CMS_URL` (each environment has its own
  CMS, FTW-58) and optional `CMS_API_TOKEN`.
- **Rollback:** go back to the previous `landing-app-<env>` tag, or stop the `landing`
  service (Caddy then answers 502 only for the landing; `/app` and `/api` keep working).

## 8. Risks and open points

- The AWS instances do not start the `web` profile yet: Terraform must set
  `COMPOSE_PROFILES=web`, `CMS_IMAGE` and `LANDING_IMAGE=fleetpulsefrontend:landing-app-<env>`
  (coordinate with Bruno, FTW-48 / FTW-123).
- No contact API: the form uses `mailto:`.
- Fonts come from Google Fonts; if blocked, the system font is used.

## 9. Links

- Jira: FTW-45, FTW-19, FTW-58, FTW-83, FTW-123, FTW-49
- Confluence: 3.1 Landing page, 3.1.1 CMS content model, 9. Decisions (ADR-006)
- Pull request: <link when opened>
