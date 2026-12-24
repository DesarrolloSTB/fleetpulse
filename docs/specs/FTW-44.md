# FTW-44: GraphQL endpoint for the fleet dashboard

| Field | Value |
| --- | --- |
| Jira | [FTW-44](https://brunosapedro123.atlassian.net/browse/FTW-44) |
| Owner | Bruno Sampedro (Backend) |
| Sprint | Sprint 4 |
| Spec status | Implemented |
| Course requirement | #14 Communication methods (GraphQL for dashboard reads, Confluence 4.8), #2 React web frontend |
| Product requirement | none (Confluence 4.8 design; ADR-005 "GraphQL for dashboard reads") |
| Branch | `feature/FTW-44-graphql` |

## 1. Context

The live map dashboard (Confluence 4.8) needs several small reads at once — how many
vehicles the account has, how many are online, how many are on a trip and how many
alerts are open. REST today answers each of them with a different call, and the web
dashboard hardcodes the "on trip" counter to `0` (`apps/web/src/App.tsx`).

The backend already exposes the same data as REST (`GET /api/v1/vehicles`,
`GET /api/v1/alerts`, `GET /api/v1/trips`), served by use cases in
`application/usecase`. This task adds a read-only GraphQL endpoint on top of those
same use cases, and the web dashboard reads its counters from it.

Depends on: Confluence 4.8 (API design), ADR-005 (communication methods), FTW-182
(counters only for the admin of Fleet or Business), FTW-199 (trips).

## 2. Requirement

- **Course requirement:** #14 Communication methods: GraphQL is the dashboard-read
  method next to REST (actions) and WebSocket (live pushes). #2 React web frontend:
  the dashboard counters consume the new endpoint.
- **Product requirement:** none numbered; the Confluence 4.8 design asks for a fleet
  dashboard summary.
- **In scope:**
  - `POST /api/v1/graphql` in core-api with four read-only queries: `vehicles`,
    `vehicle`, `routeHistory`, `fleetSummary`.
  - A new input adapter `adapters/in/graphql` that calls the use cases REST already
    uses; no SQL and no business rule in the resolver.
  - The web dashboard counters (`vehicles`, `online`, `on trip`, `alerts`) read
    `fleetSummary` through the existing `apiPost` client, refreshed about every
    15 seconds, only for the admin of Fleet or Business (FTW-182).
- **Out of scope:** mutations (the endpoint is read-only); the GraphQL WebSocket
  (subscriptions); changes to the API gateway (it already sends `/api/**` to
  core-api at 60 requests/minute); OpenAPI changes (the GraphQL schema file is the
  contract — OpenAPI and Swagger only cover REST).

## 3. Contract

**The GraphQL schema file is the contract for this endpoint**:
`apps/backend/services/core-api/src/main/resources/graphql/schema.graphqls`
(Confluence 4.8). OpenAPI (`packages/api-contract/openapi.yaml`) and Swagger only
cover the REST API and are not changed by this task.

Endpoint: `POST /api/v1/graphql` (the ticket fixes the path; the property is
`spring.graphql.http.path`, the Spring Boot 4.2 name). Requests carry a bearer
token like every protected path; without a token the answer is `401` with the same
body as REST. Errors come back as GraphQL `errors` and never show SQL, class names
or stack traces.

```graphql
type Position { time: String!, lat: Float!, lng: Float!, speed: Float, ignition: Boolean, battery: Int }
type Vehicle { id: ID!, plate: String!, online: Boolean!, lastPosition: Position, activeAlerts: [String!]! }
type FleetSummary { vehicles: Int!, online: Int!, onTrip: Int!, activeAlerts: Int! }
type Query {
  routeHistory(vehicleId: ID!, from: String!, to: String!): [Position!]!
  fleetSummary: FleetSummary!
  vehicles(online: Boolean): [Vehicle!]!
  vehicle(id: ID!): Vehicle
}
```

Semantics (the definitions the web dashboard uses today):

- `online` is `VehicleStatus.ONLINE`, the same definition the dashboard counter
  uses (`live.status`, not the separate `live.online` signal).
- `onTrip` counts distinct visible vehicles with a trip in status `ACTIVE`. A
  Personal plan has no trips (FTW-199), so its `onTrip` is `0`, not an error.
- `activeAlerts` is the count of active alerts visible to the user; `Vehicle.activeAlerts`
  lists the alert types of each vehicle, loaded with one call (no query per vehicle).
- `vehicles` and `vehicle`: the three roles (`ACCOUNT_ADMIN`, `VEHICLE_OWNER`,
  `DRIVER`), only the vehicles the user can see. `vehicle` returns `null` for a
  vehicle the user cannot see (REST answers 404 there; GraphQL answers `null`).
- `routeHistory`: `ACCOUNT_ADMIN` and `VEHICLE_OWNER` only, same rules as the REST
  history (plan days, range). A vehicle the user cannot see returns a `NOT_FOUND`
  error; outside the plan days returns `FORBIDDEN`, as REST does.
- `fleetSummary`: `ACCOUNT_ADMIN` only. It must return the same numbers as the web
  counters: `vehicles` = length of `GET /api/v1/vehicles`, `online` = its
  `live.status == ONLINE` count, `activeAlerts` = length of
  `GET /api/v1/alerts?active=true`.

Error `extensions.code` values: `NOT_FOUND`, `BAD_REQUEST`, `FORBIDDEN`, `INTERNAL`.

Abuse limit: one request may repeat `routeHistory` with aliases many times, so the
endpoint caps the query complexity of each request (`MaxQueryComplexityInstrumentation`
of graphql-java, maximum 100). Each query costs 20 plus its fields, so one request runs
at most four: the gateway limits requests, not the queries inside one. Over the limit the request answers with an error and no data. GraphiQL stays off
(`spring.graphql.graphiql.enabled=false`) and introspection is off in `prod`
(`spring.graphql.schema.introspection.enabled=false`).

A read-only account may call this endpoint: it has no mutations, so
`ReadOnlyAccountInterceptor` allows the path like it allows SOS and alerts.

UI: the Live map top bar counters (Figma operator app screen 4) — each shows the
number, or `—` before the first answer; a failed refresh keeps the last numbers.

Infrastructure: no new environment variable, image or route. The dependency
`org.springframework.boot:spring-boot-starter-graphql` (version managed by Spring
Boot 4.2.0) is added to core-api, with its test starter.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A signed-in user with a valid token | `POST /api/v1/graphql` with the `vehicles` query | The visible vehicles come back with `id`, `plate`, `online`, `lastPosition` and `activeAlerts`; alerts are loaded with one call |
| 2 | The same user | `vehicle` for a vehicle they cannot see | `data.vehicle` is `null` |
| 3 | `ACCOUNT_ADMIN` or `VEHICLE_OWNER` | `routeHistory` for a visible vehicle in range | The history points come back (`time`, `lat`, `lng`, …) |
| 4 | `ACCOUNT_ADMIN` | `fleetSummary` | `vehicles`, `online`, `onTrip` and `activeAlerts` equal the REST counters for the same data |
| 5 | No token | Any query | `401` with the REST error body |
| 6 | `DRIVER` or `VEHICLE_OWNER`; `DRIVER` | `fleetSummary`; `routeHistory` | A `FORBIDDEN` error, no data |
| 7 | History outside the plan days | `routeHistory` | `FORBIDDEN` error, the same rule as REST history |
| 8 | A read-only account | `POST /api/v1/graphql` | The query runs (the path is allowed like SOS and alerts) |
| 9 | One request with five aliased `routeHistory` queries | The query | An error and no data; four are allowed |
| 10 | The admin of a Fleet account, dashboard open | The page loads and 15 s pass | The counters refresh about every 15 s; if a refresh fails the last numbers stay on screen |
| 11 | A vehicle owner or a Personal admin | The dashboard loads | `fleetSummary` is never called (FTW-182) |
| 12 | Any error | Any query | The error shows no SQL, class name or stack trace |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit / API | The four queries, the roles, the limits and the errors of `POST /api/v1/graphql` | JUnit 5 + MockMvc with the ports mocked (as `VehicleHistoryHttpTests`) | CI on every PR |
| Unit | The web counters show the numbers, keep them after a failed refresh, and are not called for the other roles | Vitest + Testing Library (`App.test.tsx`) | CI on every PR |
| Manual | Checklist of 8.1: login, dashboard counters, GPS device sending positions | Web, QA environment |

Test case IDs from 8.1 covered by this task: none new (the dashboard counters keep
the FTW-182 and FTW-61 cases).

## 6. Observability (ODD)

- Logs: the resolver logs nothing per request (the gateway already logs every call
  with `X-Request-Id`); an unexpected exception is logged with its stack trace by
  the error advice and answered as a generic `INTERNAL` error.
- Metrics: Spring Boot's GraphQL auto-configuration times the endpoint
  (`management.metrics.graphql.autotime.enabled`, default on).
- Sentry: the error advice answers unexpected exceptions, so they are only in the logs,
  not in Sentry; GraphQL errors carry only the safe `code` and message.
- Check that it works: `POST /api/v1/graphql` with `{"query":"{ fleetSummary { vehicles } }"}`
  and a valid token answers the account's vehicle count.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, `curl -X POST
  https://qa-host/api/v1/graphql -H "Authorization: Bearer <token>" -d '{"query":"{ fleetSummary { vehicles online onTrip activeAlerts } }"}'`
  answers the four numbers; the live map top bar shows them and they refresh every
  15 s; a `DRIVER` token gets a `FORBIDDEN` error; `prod`-like introspection stays
  available in QA (it is only off in `prod`).
- **Promotion to production:** in the weekly `test` → `main` PR after the QA
  validation above passes (Confluence 6.1).
- **Configuration per environment:** none new. The path, GraphiQL off and
  introspection off in `prod` live in `application.yml`.
- **Rollback:** revert the branch; the endpoint disappears and the web falls back
  to the previous counters (the web change is in the same branch).

## 8. Risks and open points

- The web dashboard previously hardcoded "on trip" to `0`; now it shows the real
  count of vehicles with an `ACTIVE` trip. If a fleet has many active trips the
  counter changes from `0` to a real number — that is the point of the ticket.
- `fleetSummary` is `ACCOUNT_ADMIN`-only, so a Personal admin who calls the
  endpoint directly gets `FORBIDDEN` (the web never calls it for them, FTW-182).
- The complexity limit (100) is a guard, not an authentication: an authenticated
  user can still run up to 100 units of work per request, similar to many REST
  calls. The gateway rate limit (60/min) applies as always.

## 9. Links

- Jira: FTW-44
- Confluence: 4.8 API design (GraphQL), 1.3 #14 communication methods
- Pull request: <link when opened>