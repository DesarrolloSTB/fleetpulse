# FTW-62: Owner/driver screen and customer view with live updates

| Field | Value |
| --- | --- |
| Jira | [FTW-62](https://brunosapedro123.atlassian.net/browse/FTW-62) |
| Owner | Daniel Tumbaco (Frontend) |
| Sprint | Sprint 3 |
| Spec status | Implemented |
| Course requirement | #14 Communication methods (Confluence 1.3 Scope and technology checklist) |
| Product requirement | The owner or driver sees their own vehicles live; a customer sees one vehicle from a link |
| Branch | `feature/FTW-62-driver-customer-ws` |

## 1. Context

FTW-61 added the live map (Leaflet + STOMP) to the fleet app. FTW-73 added the customer link
endpoint `GET /api/public/track/{token}` in core-api, with no login. The customer app
(`apps/customer`) was a placeholder.

Depends on: FTW-60, FTW-61, FTW-73.

## 2. Requirement

- **Owner/driver:** no new screen. The fleet app map of FTW-61 already shows only the vehicles
  the user may see: core-api filters `GET /api/v1/vehicles` by role (`VEHICLE_OWNER` sees
  `owner_id`, `DRIVER` sees `driver_id`) and checks every STOMP subscription (FTW-60).
- **Customer:** the customer app opens `/track/<token>`, shows the vehicle on a map with its
  plate, state, speed and last update, and reads the link again every 5 s.
- **Decision (Daniel, Dec 10):** the customer view uses polling, not WebSocket. The STOMP
  `CONNECT` needs a Keycloak token and a customer has none. Polling every 5 s on the public
  endpoint is the permanent solution: no backend change, and the link stays the only credential.
- **Out of scope:** creating links (no UI or task yet), the Caddy route and Docker image of the
  customer app (FTW-123).

## 3. Contract

- **Request:** `GET /api/public/track/{token}` (contract `paths/public.yaml#/track`), every 5 s.
- **Answers:** 200 `{plate, kind, tripStatus?, expiresAt, live?{lat, lon, speed, recordedAt, online}}`;
  404 link not found and 410 link revoked, expired or trip ended (polling stops); any other
  error keeps polling and shows "Retrying".
- **Local dev:** Vite runs on port 5174 and proxies `/api` to `API_URL`
  (default `http://localhost:8081`, the gateway), so the browser needs no CORS.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A valid link with a position | The customer opens it | The map shows the vehicle with its plate and "Online" or "No signal" |
| 2 | The page is open | The vehicle moves | Within 5 s the marker and the text move, the map follows it |
| 3 | An expired, revoked or unknown link | The customer opens it | A clear message, and no more requests |
| 4 | The API or the network fails | 5 s pass | "Retrying" is shown and the page tries again |
| 5 | A phone screen | The page opens | The map fills the screen width (70 % of the height) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | `App`: no token, vehicle shown, refresh every 5 s, no position yet, 410 stops polling, errors retry | Vitest and Testing Library (Leaflet and `fetch` mocked) | CI on every PR |
| Manual | Insert a `share_link` row, open `http://localhost:5174/track/<token>`, move the vehicle in Redis | Browser and phone size | Local and QA |

## 6. QA and production impact

- **Configuration:** none new in core-api. The customer page must be served on the same host
  as `/api` (Caddy route in FTW-123).
- **Rollback:** revert the PR; the customer app goes back to the placeholder.

## 7. Links

- Jira: FTW-62, FTW-61, FTW-60, FTW-73
- Pull request: <link when opened>
