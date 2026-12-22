# FTW-67: Independent customer tracking page

| Field | Value |
| --- | --- |
| Jira | [FTW-67](https://brunosapedro123.atlassian.net/browse/FTW-67) |
| Spec status | Proposed |
| Product requirement | Build and deploy the customer tracking page independently of the fleet app |

## 1. Context

ADR-014 defines separate landing, fleet, and customer frontends. The customer tracking page must have its own container image and deployment so it can be released without rebuilding the fleet app.

## 2. Requirement

Build `apps/customer` as a standalone static image, publish it through the existing `apps/*/Dockerfile` discovery, and route share links at `/track/<token>` to that image. Keep the service under the `customer` Compose profile.

## 3. Contract

| Request or condition | Result |
| --- | --- |
| `GET /track/<token>` | Serve the customer tracking SPA for the share token. |
| Customer assets or `/config.json` | Serve from the customer image at the site root. |
| `GET /api/public/track/<token>` | Load tracking data through the public API. |
| Customer profile is disabled or its service is unavailable | Only customer page requests fail; other site routes remain available. |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | `apps/customer/Dockerfile` is present | Deploy workflow discovers frontend images | The customer image is published as `customer-app`. |
| 2 | Customer profile is enabled | A user opens a share link | Caddy serves the customer SPA and its own assets. |
| 3 | Customer profile is disabled | Other site routes are requested | Landing, fleet app, API, and authentication routes remain available. |
| 4 | Runtime Sentry settings are configured | Customer app starts | Its own Sentry DSN and environment are used. |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Frontend | Tracking link, API calls, and error reporting | Vitest | `apps/customer` |
| Build | Customer TypeScript and production assets | pnpm build | `apps/customer` |
| Deployment | Image discovery, profile, and Caddy paths | Workflow and Compose configuration review | CI and deployment |

## 6. Observability (ODD)

The customer browser app uses its own Sentry DSN and the configured deployment environment. Share tokens are removed from Sentry paths before events are sent.

## 7. QA and production impact

QA publishes the image as `customer-app-qa`; production promotes the verified image as `customer-app-prod`. The Compose `customer` profile remains opt-in:
after the first image is on Docker Hub, change `COMPOSE_PROFILES` to `web,customer` in the Terraform
variables of the environment and apply. Before that, the replicas could not pull the image and their sync would fail.

## 8. Risks

The page uses root-relative `/assets/` and `/config.json` paths, so Caddy must route these paths to the customer service as well as `/track/*`. If the service is not running, tracking links are unavailable until the profile is enabled, but unrelated routes continue to use their existing upstreams.
