# FTW-63: Sentry in the frontend and backend with alerts per environment

| Field | Value |
| --- | --- |
| Jira | [FTW-63](https://brunosapedro123.atlassian.net/browse/FTW-63) |
| Owner | Bruno Sampedro (DevOps/SRE) |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | Monitoring and error tracking (Confluence 1.3) |
| Product requirement | none (operations) |
| Branch | `feature/FTW-63-sentry` |

## 1. Context

`infra/compose.qa.yaml` and `compose.prod.yaml` already passed `SENTRY_DSN` to core-api, but no
service had the SDK, so nothing reached Sentry. Errors in QA and PROD were only visible in the
container logs.

## 2. Requirement

- **In scope:** the Sentry SDK in every Spring service and in the fleet web app (`apps/fleet`),
  tagged by environment; the DSNs per environment as configuration; the alert rules to create.
- **Out of scope:** performance tracing and session replay (sample rate 0); `apps/customer`
  (not deployed yet: it has no Dockerfile; add it with FTW-123); the Astro landing.

## 3. Contract

**Backend.** `backend/build-logic/.../fleetpulse.spring-service.gradle.kts` adds
`io.sentry:sentry-spring-boot-4-starter` (version `sentry` in `gradle/libs.versions.toml`) to
every service that applies the convention, so a new service gets it without a build change. The
SDK reads, through Spring relaxed binding:

| Variable | Meaning |
| --- | --- |
| `SENTRY_DSN` | Backend project DSN. Empty or unset: the SDK sends nothing (local, CI, tests) |
| `SENTRY_ENVIRONMENT` | `qa` or `production` (compose defaults) |
| `SENTRY_TAGS_SERVICE` | `core-api`, `gps-gateway`, `api-gateway` or `assistant`: one project, one tag per service |

**Frontend.** The fleet app reads `sentryDsn` and `sentryEnvironment` from its runtime
`/app/config.json` (FTW-47), filled by nginx from `PUBLIC_SENTRY_DSN` and
`PUBLIC_SENTRY_ENVIRONMENT`; in local dev from `VITE_SENTRY_DSN` / `VITE_SENTRY_ENVIRONMENT`.
`src/observability/sentry.ts` initialises Sentry only with a DSN (`tracesSampleRate: 0`,
`sendDefaultPii: false`), and `main.tsx` wraps the app in `Sentry.ErrorBoundary`. Compose passes
`FLEET_APP_SENTRY_DSN` (a separate browser project) as `PUBLIC_SENTRY_DSN`. The image is the same
in every environment: the DSN is not baked into the build.

`beforeSend` and `beforeBreadcrumb` drop the query string of every URL, because
`/app/callback` carries the OIDC `code` and `state`.

**CSP.** FTW-101 sets the CSP of `/app/*` in `infra/Caddyfile`. Sentry sends events to
`https://<org>.ingest.<region>.sentry.io`, so that branch allows `https://*.sentry.io` in
`connect-src`. Without FTW-101 there is no CSP and nothing else is needed.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | No DSN (local, CI) | A service or the app starts | It starts and sends nothing |
| 2 | `SENTRY_DSN` set in QA | core-api throws an unhandled exception | The event appears in the backend project with `environment=qa`, `service=core-api` |
| 3 | `FLEET_APP_SENTRY_DSN` set in QA | A React render error happens | The event appears in the browser project; the user sees the fallback message |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | `sentry.test.ts` (no init without DSN; DSN, environment and no PII with one), `runtimeConfig.test.ts` defaults | Vitest | CI on every PR |
| Integration | Every Spring service test suite starts with the starter and no DSN | JUnit 5 | CI on every PR |
| Manual | Trigger a test event in QA in each project | Sentry UI | QA environment |

## 6. Observability (ODD)

This task is the error channel itself. Alert rules to create in the Sentry UI (not automated):

| Project | Environment | Rule | Action |
| --- | --- | --- | --- |
| backend | production | A new issue is created | Email the team |
| backend | production | More than 10 events of an issue in 5 minutes | Email the team |
| backend | qa | More than 50 events in 1 hour | Email the DevOps owner |
| fleet-app | production | A new issue is created | Email the team |

## 7. QA and production impact

- **Setup:** create two Sentry projects (`fleetpulse-backend`, Java/Spring Boot;
  `fleetpulse-fleet-app`, React). Put their DSNs in the QA and PROD `infra/.env` as `SENTRY_DSN`
  and `FLEET_APP_SENTRY_DSN` (SSM parameters on AWS). A DSN is not a secret, but keep it out of git.
- **Validation in QA:** after the deploy, check one event per project as in the acceptance criteria.
- **Rollback:** empty the DSN variables and restart; the SDK stays inactive.

## 8. Risks and open points

- `infra/compose.aws.yaml` sets `SENTRY_DSN` only for core-api; add the other services there when
  AWS becomes the target.
- The free Sentry plan has an event quota: keep tracing at 0 until it is needed.
- No `release` is sent yet: events are not tied to a deploy. Pass the image version as
  `SENTRY_RELEASE` (backend) and a `release` field in `config.json` (frontend) when needed.
- Backend events carry the request URL. `/api/public/track/{token}` has the share-link token in
  the path: a short-lived credential that would then sit in Sentry. Scrub it with a
  `before-send` callback if that matters for the course audit.

## 9. Links

- Jira: FTW-63 (blocks FTW-98)
- Pull request: <link when opened>
