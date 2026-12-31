# @fleetpulse/landing

Public landing page of FleetPulse (FTW-45), built with **Astro 5** in server mode
(`@astrojs/node`, standalone). Every text comes from the **Strapi 5 CMS** of FTW-58
(`apps/cms`), so editors change the page without a new deploy.
Specs: [`FTW-45`](../../docs/specs/FTW-45.md) and its new design, [`FTW-237`](../../docs/specs/FTW-237.md).

## How it works

```
visitor ──> Caddy ──> landing (Astro SSR, :4321) ──> cms (Strapi, :1337)
                       in-memory cache CMS_CACHE_SECONDS (60 s)
```

- `src/lib/cms.ts`: small REST client (token optional, cache, stale on error).
- `src/lib/content.ts`: the Strapi paths (with `populate`) and the loader of the home page.
- `src/lib/format.ts`: prices, links to the app, Strapi blocks to safe HTML.
- `src/lib/estimate.ts`: the monthly price of the calculator.
- `src/lib/glass.ts` and `src/styles/glass.css`: the liquid glass. Chrome, Edge and Android bend the
  background, Safari and Firefox show frosted glass, and it is solid with "reduce transparency".
- `src/components/*.astro`: one component per section.
- `src/pages/index.astro` (home), `src/pages/legal/[slug].astro`, `src/pages/healthz.ts`.

If the CMS does not answer, the page still loads and shows a notice.

## Run locally

1. Start the CMS (see `apps/cms/README.md`): `npm run develop` on
   http://localhost:1337 with `CMS_SEED=true`.
2. From the repository root: `pnpm install`.
3. `cd apps/landing` and `pnpm dev` → http://localhost:4321

Optional: copy `.env.example` to `.env` to change `CMS_URL` or the cache
(`CMS_CACHE_SECONDS=0` shows CMS changes at once).

| Command | What it does |
| --- | --- |
| `pnpm dev` | Dev server with hot reload |
| `pnpm build` | Builds `dist/` (server + client assets) |
| `pnpm start` | Runs the built server (`node dist/server/entry.mjs`) |
| `pnpm test` | Vitest unit tests (fake Strapi built from the CMS seed) |
| `pnpm check-types` / `pnpm lint` | Types and ESLint |

## Docker

```powershell
docker build -f apps/landing/Dockerfile -t fleetpulse-landing:local .
docker run --rm -p 4321:4321 -e CMS_URL=http://host.docker.internal:1337 fleetpulse-landing:local
```

`deploy.yml` publishes it as `fleetpulsefrontend:landing-app-qa` / `landing-app-prod`.
In compose it is the `landing` service (profile `web`).

## Environment variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `CMS_URL` | `http://localhost:1337` (image: `http://cms:1337`) | Strapi base URL |
| `CMS_API_TOKEN` | empty | Optional read-only API token |
| `CMS_CACHE_SECONDS` | `60` | Seconds the CMS answer is kept in memory |
| `HOST` / `PORT` | `0.0.0.0` / `4321` | Node server |
| `APP_URL` | empty | Local only: CMS links to `/app/...` go to this URL (for example `http://localhost:5173/app/`). Empty in QA and PROD |
| `SITE_URL` | empty | Public address of the page, for the canonical link and the preview of a shared link. Compose sets it in QA and PROD |
| `PUBLIC_SENTRY_DSN` / `PUBLIC_SENTRY_ENVIRONMENT` | empty | Errors of the page in Sentry (FTW-221). Without a DSN nothing is loaded or sent |
