# FTW-58: CMS content models and acceptance of the landing page

| Field | Value |
| --- | --- |
| Jira | [FTW-58](https://brunosapedro123.atlassian.net/browse/FTW-58) |
| Owner | Daniel Tumbaco (Product Owner) |
| Sprint | Sprint 3 – Live Fleet Tracking |
| Spec status | Approved |
| Course requirement | #6 AWS and a PaaS (Strapi as headless CMS) and #22 Astro (Confluence 1.3) |
| Product requirement | none (public landing page content, Confluence 3.1) |
| Branch | `feature/FTW-58-cms-content-models` |

## 1. Context

The landing page (FTW-45) must show texts and images that change without touching code
(ADR-006, Confluence 3.1 Landing page). Confluence 3.1 marks with a pink "CMS" tag every block
whose content comes from the headless CMS: menu labels, hero, problems and solutions,
features, who it is for, platforms, plans and GPS options, contact and footer.

What exists today:

- ADR-006 accepted "Astro + headless CMS" but left the provider open (Strapi or Contentful).
  4.2 C4 Containers, 4.1 Technology stack (Done when) and the FTW-25 spike already use Strapi.
- `infra/compose.qa.yaml` and `infra/compose.prod.yaml` define a `cms` service shaped for
  Strapi (port 1337, PostgreSQL) under the `web` profile, but there is no CMS project and no
  image. The service points to the same database as the business data (`fleetpulse`).
- `docs/devops/terraform.md` marks the CMS as TODO (FTW-48).
- `apps/landing` is a placeholder.

This task closes ADR-006 with **Strapi 5**, defines the content types, ships the CMS as a
service with its own Dockerfile, and keeps one separate CMS per environment. After FTW-45 is
deployed, the Product Owner accepts the landing page in QA and PROD.

Depends on: Confluence 3.1 Landing page (FTW-19), 4.2 C4 Containers, 6.1 Containers, ADR-006,
ADR-030 repository layout (FTW-129), FTW-48 AWS replicas. Blocks: FTW-45.

## 2. Requirement

- **Course requirement:** #6 AWS and a PaaS: Strapi is the headless CMS that the course lists
  as PaaS. #22 Astro: the Astro landing reads its content from it.
- **Product requirement:** none.
- **In scope:**
  - Strapi 5 project in `apps/cms` (Node service, outside the pnpm workspace and
    outside Gradle; `deploy.yml` finds it because it has a `Dockerfile`).
  - Content types for every CMS block of 3.1 and every visible text of the Figma web landing, plus FAQ and blog (Jira) and legal pages.
  - First content (seed) with the texts of the Figma mockup.
  - Public role can only read (`find`, `findOne`) these content types.
  - CMS uses its own database `fleetpulse_cms` and its own uploads volume in QA and PROD.
  - ADR-006 closed with Strapi (repository and Confluence).
  - PO acceptance record (acta) after FTW-45 is deployed.
- **Out of scope:**
  - Astro pages and the code that reads the CMS: FTW-45.
  - Docker Hub publish and Compose deploy of the web profile: FTW-47 / FTW-123.
  - Domain, HTTPS and Cloudflare: FTW-49.
  - Translations (i18n): not asked; the landing is in English.

## 3. Contract

### 3.1 Content types (Strapi API ids)

Single types (one entry):

| API id | Fields | 3.1 section |
| --- | --- | --- |
| `site-setting` | `siteName`, `menuLinks` (link[]), `signInLabel`, `signInUrl`, `ctaLabel`, `ctaUrl`, `androidDownloadUrl`, `contactEyebrow`, `contactTitle`, `contactText`, `contactEmail`, `contactLocation`, `formName`/`formCompany`/`formEmail`/`formVehicles`/`formMessage` (form field), `formSubmitLabel`, `footerText`, `footerColumns` (link group[]), `copyright`, `footerNote` | Header, contact and footer |
| `hero` | `badge`, `title`, `subtitle`, `primaryCta` (link), `secondaryCta` (link), `trustItems` (text item[]), `image` (media) | Hero |
| `landing-page` | `seo`, `problemsHeader`, `featuresHeader`, `audiencesHeader`, `platformsHeader`, `pricingHeader` (section header), `gpsOptionsTitle`, `finalCtaTitle`, `finalCtaText`, `finalCtaPrimary` (link), `finalCtaSecondary` (link) | Section titles, final CTA (footer) and SEO |

Collection types (many entries, sorted by `order`):

| API id | Fields | 3.1 section |
| --- | --- | --- |
| `problem-solution` | `problem`, `problemText`, `solution`, `solutionText`, `icon`, `order` | Problems and solutions |
| `feature` | `title`, `description`, `icon`, `order` | Features |
| `audience` | `role` (company, personal-owner, customer), `title`, `description`, `icon`, `order` | Who it is for |
| `platform` | `name`, `description`, `icon`, `linkLabel`, `linkUrl`, `order` | Platforms |
| `plan` | `name`, `slug`, `pricePerVehicle`, `currency`, `features` (text item[]), `highlighted`, `badge`, `ctaLabel`, `order` | Pricing |
| `gps-option` | `name`, `price`, `billing` (once, monthly, free), `description`, `personalOnly`, `order` | Pricing (GPS options) |
| `faq` | `question`, `answer`, `order` | FAQ (Jira) |
| `blog-post` | `title`, `slug`, `excerpt`, `content` (rich text), `cover` (media) | Blog (Jira) |
| `legal-page` | `title`, `slug`, `content` (rich text) | Footer links Privacy policy and Terms of use |

Shared components: `shared.link` (`label`, `url`), `shared.text-item` (`text`),
`shared.section-header` (`eyebrow`, `title`, `subtitle`), `shared.link-group` (`title`, `links`),
`shared.form-field` (`label`, `placeholder`) and `shared.seo` (`metaTitle`, `metaDescription`, `shareImage`).

Rule: every visible text of the Figma web landing (*Landing – Web 1440*) comes from the CMS,
except the texts inside the hero product picture (fake dashboard) and the icons.
Only `blog-post` uses draft and publish; the other types are live when saved.

### 3.2 REST API read by the landing (FTW-45)

`GET {CMS_URL}/api/<plural>` and `GET {CMS_URL}/api/<single>` (Strapi 5 REST, flat
`data`), for example `GET /api/plans?sort=order:asc&populate=*` and
`GET /api/hero?populate=*`. No token is needed for reads; writes need an admin login.

### 3.3 Files and configuration

| Path | Change |
| --- | --- |
| `apps/cms/` | New Strapi 5 project (`package.json`, `config/`, `src/api/*`, `src/components/*`, `src/index.js`, `data/seed.json`, `.env.example`, `README.md`) |
| `apps/cms/Dockerfile` | New. Build context is the repository root, like the Java services |
| `infra/db/init-cms.sql` | New: `CREATE DATABASE fleetpulse_cms` for new PostgreSQL volumes |
| `infra/compose.qa.yaml`, `infra/compose.prod.yaml` | `cms` uses `fleetpulse_cms`, Strapi secrets and an uploads volume |
| `infra/compose.aws.yaml` | `cms` on the AWS replicas connects to RDS with TLS (`DATABASE_SSL`) |
| `infra/terraform/modules/environment/user_data.sh.tftpl` | Creates `fleetpulse_cms` on RDS at boot, like the `keycloak` database |
| `infra/.env.example` | Strapi secrets (`CMS_APP_KEYS`, `CMS_ADMIN_JWT_SECRET`, ...) |
| `docs/adr/ADR-006-landing-page.md` | Decision: Strapi 5, self-hosted, one per environment |

Environment variables of the CMS: `DATABASE_CLIENT` (`sqlite` locally, `postgres` in QA and
PROD), `DATABASE_*`, `APP_KEYS`, `API_TOKEN_SALT`, `ADMIN_JWT_SECRET`, `TRANSFER_TOKEN_SALT`,
`JWT_SECRET`, `ENCRYPTION_KEY`, `CMS_SEED` (`true` loads the seed only when the CMS is empty).

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The CMS runs with an empty database and `CMS_SEED=true` | It starts | Every content type has the Figma texts (3 plans, 3 problems, 6 features, 3 audiences, 3 platforms, 3 GPS options, 5 section headers, final CTA, footer columns, 2 legal pages) |
| 2 | The CMS is running | A visitor calls `GET /api/plans` without a token | 200 with the three plans |
| 3 | The CMS is running | A visitor calls `POST /api/plans` without a token | 403 (the public role can only read) |
| 4 | Two CMS instances (QA and PROD) | The hero title is changed in QA | The PROD hero title does not change (Jira criterion 1) |
| 5 | The `cms` image | `docker build -f apps/cms/Dockerfile .` | The image builds and the container answers `/_health` with 204 |
| 6 | FTW-45 is deployed in QA and PROD | The PO reviews the landing with the checklist | The acceptance record is published in Confluence (Jira criterion 2) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Integration | Seed, public read, public write denied | `node scripts/smoke.mjs` against a running CMS | Locally before the commit |
| Manual | QA and PROD separation (criterion 4) with two local instances, then in AWS | Browser + admin panel | Locally, then QA and PROD |
| Manual | Acceptance of the landing (criterion 6) | PO checklist (Confluence acta) | QA and PROD |

## 6. Observability (ODD)

Strapi logs every request at `info` to stdout (Docker logs). `GET /_health` returns 204 and is
used by the Compose healthcheck. Sentry is not added in this task (ADR-018, Sprint 6).

## 7. QA and production impact

- **Validation in QA:** create the database once on the existing PostgreSQL volume
  (`docker compose exec postgres psql -U $POSTGRES_USER -c "CREATE DATABASE fleetpulse_cms"`),
  set the CMS secrets in `.env`, start with `COMPOSE_PROFILES=web`, open the admin panel and
  create the first admin user, then call `GET /api/plans`.
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check. PROD gets
  its own secrets, database and admin user, so its content is independent.
- **Configuration per environment:** different Strapi secrets per environment; never commit
  them (only `.env.example`).
- **Rollback:** stop the `cms` service; the landing keeps its last build.

## 8. Risks and open points

- The admin panel (`/admin`) should not be public in PROD; Caddy and Cloudflare rules are
  part of FTW-49.
- Content edited in QA is not copied to PROD automatically. The seed gives both the same
  start; later changes are made in each environment (that is the point of criterion 4).
- The acceptance record waits for FTW-45 and for a PROD environment on AWS.
- On the AWS replicas (FTW-48) each EC2 keeps its own uploads folder. The seed has no
  images, so this only matters when an editor uploads one; moving uploads to S3 is a
  follow-up.
- `user_data.sh.tftpl` only runs on new instances; on a running replica create the database
  once by hand (same command as in section 7, with `-h $DB_HOST`).

## 9. Links

- Jira: FTW-58, FTW-45, FTW-47, FTW-49, FTW-123
- Confluence: 3.1 Landing page (Astro), 4.1, 4.2, 6.1, 9. Decisions (ADR-006)
- Pull request: <link when opened>
