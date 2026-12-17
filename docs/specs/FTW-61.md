# FTW-61: Logistics operator live map with WebSocket updates

| Field | Value |
| --- | --- |
| Jira | [FTW-61](https://brunosapedro123.atlassian.net/browse/FTW-61) |
| Owner | Daniel Tumbaco (Frontend) |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | #14 Communication methods (Confluence 1.3 Scope and technology checklist) |
| Product requirement | Live map of US-05 (Confluence 2.1): the marker moves without reloading |
| Branch | `feature/FTW-61-live-map-ws` |

## 1. Context

The fleet app (`apps/web`) had the Keycloak login and the vehicle list (FTW-46), but
no map. FTW-60 added the STOMP endpoint `/ws` in core-api and FTW-65 added the map states
(`VehicleMapState`, `MapLegend`) in `@fleetpulse/ui`. This task joins both in the operator
screen.

Depends on: FTW-46, FTW-60, FTW-65, Confluence 4.7 and 5.3.

## 2. Requirement

- **Course requirement:** #14: WebSocket (STOMP) for the real-time part, REST for the first load.
- **Product requirement:** the operator sees every vehicle on a map and the markers move in
  real time.
- **In scope:**
  - Leaflet map (OpenStreetMap tiles) above the vehicle list, MVVM like the list.
  - First markers from the `live` field of `GET /api/v1/vehicles`.
  - One STOMP subscription per vehicle; every message updates the same TanStack Query cache
    (`["vehicles"]`), so the list and the map always agree.
  - Polling of the vehicle list every 15 s while the socket is down.
  - Marker state from FTW-65: online = Normal, offline or never reported = No signal.
- **Out of scope:**
  - Producing positions in Redis (FTW-59 and the gps-gateway publisher).
  - Speeding, engine on and SOS states: they need the alert feature (Sprint 4).
  - Owner, driver and customer screens: FTW-62.

## 3. Contract

- **Event (WebSocket):** `ws(s)://<api host>/ws` (same host as `apiBaseUrl`, `/ws` instead of
  `/api`, so no new configuration). The `CONNECT` frame carries
  `Authorization: Bearer <access token>`. Heartbeat 10 s both ways, reconnect every 5 s.
  Topic `/topic/vehicle.{id}.position`. Message of 4.7:
  `{"vehicleId","time","lat","lng","speed","online"}`. It is stored in the cache as `LiveState`
  (`lng` becomes `lon`, `time` becomes `recordedAt`).
- **UI:**

| Piece | File | What it does |
| --- | --- | --- |
| View model | `src/features/map/useLivePositions.ts` | STOMP client, writes messages into the cache, polls when offline, returns `connected` |
| View | `src/features/map/LiveMapView.tsx` | Map, one marker per vehicle with `VehicleMapState` (icon + plate), `MapLegend`, "Live" or "Reconnecting" status |
| Row | `src/features/vehicles/vehicleRow.ts` | Adds `position` (`[lat, lon]` or `null`) |
| API client | `src/services/apiClient.ts` | `liveUrl()` builds the `/ws` URL from the API base URL |

New dependencies: `leaflet`, `react-leaflet`, `@stomp/stompjs` (and `@types/leaflet`).

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A signed-in operator with vehicles | The screen opens | The map shows one marker per vehicle that has a `live` position, with its plate and state |
| 2 | The map is open and connected ("Live") | A position is published on `vehicle.{id}.position` | The marker and the table row move without reloading |
| 3 | The socket is down | 15 s pass | The vehicle list is read again and the status says "Reconnecting" |
| 4 | A vehicle is offline or never reported | The map is drawn | It shows "No signal" (offline) or no marker (never reported) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | `useLivePositions`: URL, token, cache update, polling when offline | Vitest and Testing Library (STOMP client mocked) | CI on every PR |
| Unit | `LiveMapView`: markers, states and status text | Vitest and Testing Library (Leaflet mocked) | CI on every PR |
| Manual | `redis-cli PUBLISH vehicle.<id>.position '<json>'` moves the marker | Fleet app, local and QA | Local and QA |
| End to end | Map moves in the browser | Playwright (FTW-70) | QA environment |

## 6. Observability (ODD)

- The status text shows "Live" or "Reconnecting" to the operator.
- Failed REST calls are already logged by `apiClient` and reported to Sentry (FTW-63).
- core-api logs connect, disconnect and rejected subscriptions (FTW-60).

## 7. QA and production impact

- **Validation in QA:** sign in to the fleet app, publish a position in the QA Redis with
  `redis-cli PUBLISH`, see the marker move. With a producer (FTW-59) a phone position must
  move it in under one second (Definition of done).
- **Promotion to production:** in the weekly `test` → `main` PR after the QA check (6.1).
- **Configuration per environment:** none new. Caddy already sends `/ws/*` to the gateway and
  core-api already allows the web and Tauri origins.
- **Rollback:** revert the PR; the vehicle list keeps working.

## 8. Risks and open points

- Until FTW-59 publishes positions in Redis, the Definition of done can only be shown with
  `redis-cli PUBLISH`.
- OpenStreetMap tiles are free for low traffic only; a paid tile server is a later decision.

## 9. Links

- Jira: FTW-61, FTW-60, FTW-65, FTW-62
- Confluence: 4.7 GPS ingestion protocols and WebSocket channels, 5.3 Redis live-state key schema
- Pull request: <link when opened>
