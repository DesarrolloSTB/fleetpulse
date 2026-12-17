# FTW-64: QA Live Tracking Preparation & Acceptance Gate

| Field | Value |
| --- | --- |
| Jira | `FTW-64` |
| Owner | Product Owner |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | #14 Communication methods, #21 QA & testing (Confluence 1.3 Scope and technology checklist) |
| Product requirement | US-05, US-06 (Live map, driver view, and customer tracking QA acceptance) |
| Branch | `feature/FTW-64-qa-tracking-acceptance` |

## 1. Context

Before promoting live tracking stories (`FTW-60`, `FTW-61`, `FTW-62`) from QA (`test`) to production (`main`), the Product Owner needs a repeatable way to replay simulated GPS telemetry against the OsmAnd ingestion endpoint (`/api/osmand`) and a structured QA -> PROD acceptance record.

What exists today:
- `api-gateway` routes `/api/osmand` and `/api/osmand/**` to `gps-gateway` without JWT (rate-limited at 60 requests per 60s window per IMEI).
- `gps-gateway` exposes `OsmandController` (`GET`/`POST /api/osmand`) accepting `id`, `lat`, `lon`, `timestamp` (Unix seconds), `speed` (knots), and `bearing`.
- `core-api` exposes STOMP WebSocket `/ws` (`FTW-60`) and `/api/public/track/**`.

Depends on: `docs/definition-of-done.md`, `docs/specs/FTW-60.md`, Confluence 4.7 (GPS ingestion protocols) and 6.1 (Delivery pipeline).

## 2. Requirement

- **Course requirement:** #14 / #21: Provide repeatable QA verification tooling and acceptance documentation before production promotion.
- **Product requirement:** Prepare acceptance criteria and simulation tooling for US-05 / US-06 live tracking.
- **In scope:**
  - Zero-dependency Node.js OsmAnd GPS simulator (`apps/e2e/gps-simulator/simulate.mjs` + `README.md`) replaying a Quito, Ecuador route for one or more IMEIs via `POST /api/osmand` with configurable `BASE_URL` (default `http://localhost:8081`), interval, speeding mode, and no-signal mode.
  - QA acceptance record and QA -> PROD gate checklist (`docs/qa/FTW-64-live-tracking-acceptance.md`).
- **Out of scope:**
  - Executing the live QA test session or making the final go/no-go decision (owned by the Product Owner).
  - Simulating SOS or engine-on (`ignition`) states (cannot be simulated until the backend supports them).
  - Implementing missing runtime features (`FTW-59` Redis/Mongo publisher, `FTW-61` live map UI, `FTW-62` customer/driver views).

## 3. Contract

- **Infrastructure or tooling:**
  - `apps/e2e/gps-simulator/simulate.mjs`: CLI script sending `POST` requests (10s timeout) to `${BASE_URL}/api/osmand` with query parameters `id`, `lat`, `lon`, `timestamp`, `speed` (in knots), and `bearing`. Exits with code `1` if any request fails or if CLI arguments are invalid.
  - Environment variables:
    - `BASE_URL` (default `http://localhost:8081`; never hard-code QA/PROD URLs)
    - `IMEIS` (comma-separated IMEIs; default `000000000043001`)
    - `INTERVAL_MS` (default `2000`; warns if `< 1000` due to 60 req/60 s per-IMEI rate limit)
  - `docs/qa/FTW-64-live-tracking-acceptance.md`: Acceptance table for `FTW-60`, `FTW-61`, `FTW-62` and QA -> PROD gate checklist.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | Node.js 24+ is installed | The simulator is run with default options (`--dry-run` or against local stack) | It targets `http://localhost:8081/api/osmand` via `POST` using Ecuador coordinates, Unix seconds timestamps, and speed in knots |
| 2 | `--mode speeding` is passed | The simulator builds OsmAnd requests | Speed uses the `115 km/h` test value (converted to knots) |
| 3 | `--mode no-signal` is passed | The simulator runs | It sends 2 route steps and stops immediately so the vehicle transitions to offline/no-signal after TTL expiry |
| 4 | Invalid numeric arguments or failed HTTP requests occur | The simulator runs | It exits with a non-zero exit code and prints `sent=X failed=Y` for request runs |
| 5 | The Product Owner opens `docs/qa/FTW-64-live-tracking-acceptance.md` | Reviewing Sprint 3 live tracking stories | Each story (`FTW-60`, `FTW-61`, `FTW-62`) has simulator steps, expected results (noting pending dependencies), empty result/decision columns, and a QA -> PROD gate checklist |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Dry-run | CLI flags, validation errors, URL encoding, modes (`normal`, `speeding`, `no-signal`) | `node apps/e2e/gps-simulator/simulate.mjs --dry-run` | Local |
| Manual | Full end-to-end live tracking in QA | `apps/e2e/gps-simulator/simulate.mjs` + `docs/qa/FTW-64-live-tracking-acceptance.md` | QA environment (Product Owner) |

## 6. Observability (ODD)

Not applicable (QA tooling and acceptance documentation only; no runtime service code).

## 7. QA and production impact

- **Validation in QA:** The Product Owner runs `apps/e2e/gps-simulator/simulate.mjs` against the QA `BASE_URL` and records pass/fail results in `docs/qa/FTW-64-live-tracking-acceptance.md`.
- **Promotion to production:** `test` -> `main` weekly PR proceeds only after the QA -> PROD gate checklist is signed off.
- **Configuration per environment:** None; `BASE_URL` and `IMEIS` are passed at runtime.
- **Rollback:** Revert the PR; no runtime services or database schemas are affected.

## 8. Risks and open points

- `gps-gateway` currently uses `LogPositionPublisher` (logs only, does not publish to Redis/MongoDB until `FTW-59` is merged).
- `OsmandController` does not yet support SOS or engine-on (`ignition`) parameters; those states cannot be simulated until backend support is added.
- `apps/web` and `apps/customer` do not yet have the live map / customer tracking views merged on `origin/dev`.

## 9. Links

- Jira: `FTW-64`, `FTW-60`, `FTW-61`, `FTW-62`
- Confluence: 4.7 GPS ingestion protocols, 6.1 Delivery pipeline, 8.1 QA test plan
- Pull request: <link when opened>
