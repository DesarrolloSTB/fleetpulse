# FTW-64: QA Live Tracking Acceptance Record & QA -> PROD Gate

- **Jira:** `FTW-64`
- **Target environment:** QA (do **not** run the simulator against PROD)
- **Simulator:** `node apps/e2e/gps-simulator/simulate.mjs` (see `apps/e2e/gps-simulator/README.md`)
- **Decision owner:** Product Owner (go / no-go)

## Prerequisites in QA

1. Ensure test vehicles and registered IMEIs exist in QA PostgreSQL (`gps_device.imei`).
   - Local demo seed IMEIs for reference: `000000000043001` (`DEMO-001`), `000000000043002` (`DEMO-002`), `000000000043003` (`DEMO-003`).
2. Set `BASE_URL` to the QA API Gateway URL when running the simulator:
   ```bash
   BASE_URL=https://<qa-gateway-host> node apps/e2e/gps-simulator/simulate.mjs --imeis <qa-imei> --cycles 0 --interval-ms 2000
   ```
3. Open the Fleet app (`fleet`) logged in as an account admin/owner/driver, and open a Customer tracking link (`customer`) for the same vehicle.

## Sprint Story Acceptance Table

| Story | Scope | Steps Using Simulator | Expected Result | Result | Accepted / Sent Back + Reason |
| --- | --- | --- | --- | --- | --- |
| **FTW-60** | Live position ingestion & WebSocket push (`/api/osmand` -> Redis -> `/ws`) | 1. Run `BASE_URL=<qa-url> node apps/e2e/gps-simulator/simulate.mjs --imeis <imei> --interval-ms 2000`.<br>2. Observe HTTP responses from `/api/osmand` (`POST` with `id`, `lat`, `lon`, `timestamp`, `speed`, `bearing`).<br>3. Subscribe to `/topic/vehicle.<id>.position` over STOMP `/ws` with a valid Keycloak JWT. | Every `/api/osmand` request returns HTTP `200 OK`.<br>*(Pending FTW-59)*: `vehicle:{id}:state` is updated in Redis and subscribed STOMP clients receive the position JSON. | | |
| **FTW-61** | Live map (markers, speeding, no-signal state) | 1. **Normal movement:** Run `BASE_URL=<qa-url> node apps/e2e/gps-simulator/simulate.mjs --imeis <imei> --cycles 0 --interval-ms 2000`.<br>2. **Speeding:** Run `BASE_URL=<qa-url> node apps/e2e/gps-simulator/simulate.mjs --imeis <imei> --mode speeding` (sends `115 km/h` as a test value; backend has no speed limit yet).<br>3. **No signal:** Run `BASE_URL=<qa-url> node apps/e2e/gps-simulator/simulate.mjs --imeis <imei> --mode no-signal` (stops after 2 route steps) and wait for the online TTL to expire. | *(Pending FTW-59 / FTW-61)*:<br>1. Vehicle marker moves smoothly along the Quito route without reloading.<br>2. Vehicle displays speeding state/alert for the `115 km/h` test value once speed-limit rules exist.<br>3. Vehicle transitions to offline / no-signal state once updates stop and TTL expires.<br>*(Note: SOS / engine-on cannot be simulated until the backend supports them.)* | | |
| **FTW-62** | Driver & customer live tracking view | 1. Open the driver view in `fleet` and the shared tracking link (`/api/public/track/<token>`) in `customer` for the simulated vehicle.<br>2. Run `BASE_URL=<qa-url> node apps/e2e/gps-simulator/simulate.mjs --imeis <imei> --cycles 0 --interval-ms 2000`.<br>3. Stop the simulator and verify stale/offline handling. | *(Pending FTW-59 / FTW-62)*: Both driver and customer views resolve the vehicle, display updated Quito coordinates and speed in real time, and reflect offline status when telemetry stops. | | |

## Pre-QA Codebase Readiness Notes (Observed on `origin/dev`)

Before scheduling the QA session, note the following gaps observed during preparation:
- `apps/backend/services/gps-gateway`: `LogPositionPublisher` currently logs received positions only (`FTW-59` is required to write `vehicle:{id}:state` to Redis and publish to Redis pub/sub / MongoDB).
- `apps/backend/services/gps-gateway`: `OsmandController` currently parses `id`, `lat`, `lon`, `timestamp`, `speed`, and `bearing`; SOS and engine-on (`ignition`) cannot be simulated until the backend supports them.
- `apps/web` and `apps/customer`: `fleet` currently renders `VehicleListView` (no live map component yet) and `customer` is a placeholder screen (`FTW-61` and `FTW-62` frontend implementations must be merged to `test` before QA acceptance can pass).

## QA -> PROD Gate Checklist

- [ ] **All sprint stories accepted:** Every row in the Sprint Story Acceptance Table above is marked **Accepted** (or any **Sent Back** story is excluded from the release).
- [ ] **CI green on `test`:** Build, lint, unit, integration, and contract tests pass on the `test` branch.
- [ ] **OpenAPI & SDD specs current:** `packages/api-contract/openapi.yaml` and `docs/specs/FTW-*.md` match the deployed behavior.
- [ ] **Observability verified in QA:** `/actuator/health` reports `UP` for `db`, `mongo`, and `redis`; no unexpected 5xx errors in gateway/core-api/gps-gateway logs or Sentry.
- [ ] **No secrets in repo or logs:** `.env` files, tokens, and QA/PROD URLs are not committed.
- [ ] **Product Owner sign-off:** Weekly `test` -> `main` PR approved by Thursday 18:00 (Confluence 6.1).

**Product Owner Decision:** `[ ] GO TO PROD` / `[ ] NO-GO (HOLD)`
**Signed by:** ______________________ **Date:** ______________________
