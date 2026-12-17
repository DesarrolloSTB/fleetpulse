# FTW-16: Document the REST API as an OpenAPI contract

| Field | Value |
| --- | --- |
| Jira | [FTW-16](https://brunosapedro123.atlassian.net/browse/FTW-16) |
| Owner | Esteban Narváez (Backend) |
| Sprint | Sprint 1 – Discovery & Documentation (carried over to Sprint 2) |
| Spec status | Implemented (contract only, no endpoint code) |
| Course requirement | #14 and #18 (Jira labels `req-14`, `req-18`; Confluence 1.3) |
| Product requirement | Endpoints of the user stories in Confluence 2.1 (US-07 route history) |
| Branch | `feature/FTW-16-openapi` |

## 1. Context

Confluence 4.6 lists the REST endpoints of FleetPulse, but `packages/contracts/openapi.yaml`
was an empty placeholder. The first draft of the split contract was lost before it was
committed, so the contract is rebuilt from the 4.6 endpoint table, the ERD
(`infra/db/postgres/schema.sql`, 5.1) and the gateway routes
(`backend/api-gateway/src/main/resources/application.yml`, ADR-015). The frontend generates its
API types from this file (ADR-016, ADR-029).

## 2. Requirement

- **In scope:** OpenAPI 3.0.3 contract split into small files, with payloads, status codes,
  allowed roles (`x-roles`), security schemes and one error format for every endpoint of 4.6.
- **Out of scope:**
  - The endpoint code (core-api: FTW-43 starts with `GET /api/v1/vehicles`).
  - Engine and door commands and engine stop requests: Sprint 5 (FTW-87).
  - GraphQL (4.8) and WebSocket channels (4.7): FTW-29 and FTW-17.

## 3. Contract

Files in `packages/contracts/`:

| File | Content |
| --- | --- |
| `openapi.yaml` | Info, server `/api`, tags, security schemes and the list of paths |
| `components.yaml` | Shared parameters, responses and schemas (`Error`, `Vehicle`, `Trip`...) |
| `paths/public.yaml` | Plans, sign up, payment webhook, public tracking link |
| `paths/devices.yaml` | Android tracker positions and OsmAnd |
| `paths/vehicles.yaml` | Vehicles, live state, history, share links, SOS, alerts |
| `paths/account.yaml` | Subscription and users |
| `paths/trips.yaml` | Trips, saved routes, customers |
| `paths/assistant.yaml` | AI assistant and semantic search |

Rules:

- Paths match the gateway: protected paths under `/api/v1`; `/api/public/track/**`,
  `/api/osmand` and `/assistant/**` keep the gateway routes without `/v1`.
- Security: `bearerAuth` (Keycloak JWT) by default; `trackerToken` (`X-Tracker-Token`) for
  the Android tracker; `paymentSignature` (`X-Signature`) for the payment webhook; none for
  plans, sign up, public links and OsmAnd.
- Errors: `Error` with `code`, `message`, `details`. Status codes 400, 401, 402, 403, 404,
  409, 410 and 422 as in 4.6.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The contract files | `npx @redocly/cli lint packages/contracts/openapi.yaml` runs | It reports no errors |
| 2 | The contract files | `npx @redocly/cli bundle packages/contracts/openapi.yaml -o openapi.bundle.yaml` runs | One file is created and it opens in Swagger Editor without errors |
| 3 | The 4.6 endpoint table (without engine commands) | It is compared with the contract | Every endpoint has a path, payload, status codes and `x-roles` |
| 4 | The gateway routes | The contract paths are compared with them | Every path is served by a gateway route |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| API contract | Structure, references and path parameters | Redocly CLI lint | Local, before the PR |
| Manual | Bundle opens and reads well | Swagger Editor | Local |
| Manual | Frontend review of payloads | Review by Daniel in the PR | GitHub |

## 6. Observability (ODD)

Not applicable: the task has no runtime code.

## 7. QA and production impact

- **Validation in QA:** none at runtime; the contract is a document. Lint runs again before the
  merge to `test`.
- **Promotion to production:** with the weekly `test` → `main` PR.
- **Configuration per environment:** none.
- **Rollback:** revert the commit.

## 8. Risks and open points

- The gateway `public-paths` do not include `/api/v1/tracker/**`, so today the Android tracker
  would get 401. To agree with Bruno (FTW-50) before the tracker is built.
- Confluence 4.6 says OpenAPI 3.1; the contract is 3.0.3 (wider tool support). 4.6 is updated
  after this PR.

## 9. Links

- Jira: FTW-16
- Confluence: 4.6 REST API (OpenAPI), 5.1 ERD, 4.2 containers and routes
- Pull request: <link when opened>
