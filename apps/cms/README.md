# cms – FleetPulse headless CMS (Strapi 5)

Content of the public landing page (`apps/landing`, FTW-45). Decision: ADR-006.
Spec: [`docs/specs/FTW-58.md`](../../../docs/specs/FTW-58.md). Design: Confluence *3.1 Landing page (Astro)*.

This is a Node.js service. It **is** part of the pnpm workspace (`apps/*`) and **not** a Gradle
project: it has its own `package.json` and its own `Dockerfile`.

## Content types

| API id | Kind | What it holds | REST endpoint |
| --- | --- | --- | --- |
| `site-setting` | Single | Menu, Sign in, contact, contact form, footer columns and copyright | `GET /api/site-setting` |
| `hero` | Single | Badge, title, subtitle, two buttons and a note | `GET /api/hero` |
| `landing-page` | Single | SEO, the title and the cards of each section, and the final call to action | `GET /api/landing-page` |
| `problem-solution` | Collection | The three problems and their solution | `GET /api/problem-solutions` |
| `feature` | Collection | The six feature cards | `GET /api/features` |
| `audience` | Collection | Company, Personal owner, Customer | `GET /api/audiences` |
| `platform` | Collection | Web, desktop and Android, with links | `GET /api/platforms` |
| `plan` | Collection | Personal, Fleet and Business: price with phone, price with GPS, most vehicles and features | `GET /api/plans` |
| `gps-option` | Collection | Use my phone, buy the GPS | `GET /api/gps-options` |
| `faq` | Collection | Questions and answers | `GET /api/faqs` |
| `legal-page` | Collection | Privacy policy and terms of use (draft texts, the PO must review them) | `GET /api/legal-pages` |

Shared components: `shared.link` (label, url), `shared.text-item` (text), `shared.section-header`
(eyebrow, title, subtitle), `shared.link-group` (title, links), `shared.form-field` (label,
placeholder), `shared.card` (icon or badge, title, description, tags) and `shared.seo` (metaTitle,
metaDescription, shareImage).

`populate=*` only fills the first level. For the footer columns (a component inside a
component) ask for them by name: `GET /api/site-setting?populate[footerColumns][populate]=links&populate[menuLinks]=true`.
Collections have an `order` field: read them with `?sort=order:asc`. Add `?populate=*` to get
components and images. Example: `GET /api/plans?sort=order:asc&populate=*`.

The **public role can only read** (`find`, `findOne`); this is set on every start in
`src/index.js`. Writing needs an admin user of the admin panel.

## Run locally

Requirements: Node.js 22 or 24.

```bash
# from the repository root (the CMS is a pnpm workspace package)
pnpm install --filter @fleetpulse/cms...
cd apps/cms
cp .env.example .env      # then change the secrets
pnpm develop              # admin panel at http://localhost:1337/admin
```

The first time, the admin panel asks you to create the first admin user. With `CMS_SEED=true`
the CMS loads `data/seed.json` (the landing texts) when its database is empty. Locally the
database is the SQLite file `.tmp/data.db`; delete it to start again.

In `develop` mode you can also change the content types in the *Content-Type Builder*: Strapi
writes the change to `src/api/` and it goes into the next commit.

## Tests

With the CMS running:

```bash
pnpm run smoke                                  # against http://localhost:1337
node scripts/smoke.mjs http://localhost:1337 http://localhost:1338
```

The second form compares the hero title of two CMS (for example QA and PROD) to prove they are
separate.

## Docker

```bash
# from the repository root
docker build -f apps/cms/Dockerfile -t fleetpulse-cms:local .
```

`deploy.yml` publishes it as `fleetpulse:cms-qa` / `fleetpulse:cms-prod` because it finds
`apps/cms/Dockerfile`.

## QA and PROD

Service `cms` in `infra/compose.qa.yaml` and `infra/compose.prod.yaml` (profile `web`):

- database `fleetpulse_cms` on the PostgreSQL of that environment (created by
  `infra/db/init-cms.sql` on new volumes; on an existing volume run once
  `docker compose exec postgres psql -U "$POSTGRES_USER" -d postgres -c "CREATE DATABASE fleetpulse_cms"`),
- uploads in the volume `fleetpulse-<env>-cms-uploads`,
- secrets `CMS_*` in `infra/.env` (different in each environment, see `infra/.env.example`).

Because each environment has its own instance, database and admin users, a change in the QA
CMS never changes PROD.

### Replace the texts of an environment

`CMS_SEED=true` only fills an empty database. After a deploy that changes `data/seed.json`, run once:

```bash
docker compose exec cms node scripts/replace-content.js
```

It replaces the landing texts, also the ones changed in the panel. Legal pages and blog posts stay.

### Database TLS (RDS)

In QA and PROD the CMS uses PostgreSQL with TLS: `DATABASE_SSL=true` and, by default,
`DATABASE_SSL_REJECT_UNAUTHORIZED=true`. The RDS certificate is signed by the AWS RDS CA,
which is **not** in the Node.js trust store, so pass the CA bundle in `DATABASE_SSL_CA`:

- as a path to the CA file mounted in the container, e.g.
  `DATABASE_SSL_CA=/etc/ssl/certs/rds-global-bundle.pem`, or
- as the PEM content itself (with `\n` between lines), for example from an
  `infra/.env` secret.

Download the global bundle (or the one for the RDS region, e.g. `eu-west-1`):

```bash
curl -o global-bundle.pem https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem
# region-specific:
# curl -o eu-west-1-bundle.pem https://truststore.pki.rds.amazonaws.com/eu-west-1/eu-west-1-bundle.pem
```

See the AWS guide *Using SSL/TLS to encrypt a connection to a DB instance*
(<https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/UsingWithRDS.SSL.html>).

Only for a quick test against an RDS instance without the CA file, set
`DATABASE_SSL_REJECT_UNAUTHORIZED=false`; do not use it in QA or PROD, because it accepts
any certificate and loses the protection against a man-in-the-middle.
