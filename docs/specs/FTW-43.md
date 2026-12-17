# FTW-43: Core API and vehicle list

| Field | Value |
| --- | --- |
| Jira | [FTW-43](https://brunosapedro123.atlassian.net/browse/FTW-43) |
| Owner | Esteban Narváez (Backend) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Draft |
| Course requirement | #11 Databases and #14 Communication methods |
| Product requirement | Vehicle list for the Sprint 2 fleet app |
| Branch | `feature/FTW-43-core-api` |

## 1. Context

`backend/core-api` is a Spring Boot skeleton. The fleet app (FTW-46) needs a vehicle list
through the API gateway (FTW-50) using the OpenAPI contract from FTW-16.

## 2. Requirement

- Configure Spring Data JPA for PostgreSQL and configure Spring Data MongoDB and Redis.
  Read connection settings from the environment.
- Implement the vehicle list, synthetic demo fixtures, database health checks and an endpoint
  integration test. Document local startup with `infra/compose.yaml`.
- FTW-56 supplies the resource server and CORS configuration. GraphQL, position writes to
  MongoDB and the full Testcontainers suite belong to FTW-44, FTW-59 and FTW-55.

## 3. Contract

- `GET /api/v1/vehicles` takes a Keycloak bearer token. It returns HTTP 200 with an array of
  [Vehicle objects](../packages/contracts/components.yaml), or 401 without valid credentials
  at the gateway. The [OpenAPI operation](../packages/contracts/paths/vehicles.yaml) defines
  visibility. Resolve the authenticated subject through `user_profile.keycloak_id`, then
  scope the query to the profile's account. An account admin sees the account fleet. A
  vehicle owner or driver sees only vehicles assigned to their profile in that role.
  Apply the visibility filter before reading live state.
- PostgreSQL supplies registered vehicle and device data from `vehicle` and `gps_device`.
  Redis supplies the last known state from `vehicle:{id}:state`. Omit `live` when the key
  is absent. When present, map the coordinates and timestamp to `lat`, `lon` and
  `recordedAt`, along with the available online status, speed in km/h and heading.
- MongoDB participates in the health check. The vehicle list reads from PostgreSQL and Redis.

## 4. Acceptance criteria

| Given | When | Then |
| --- | --- | --- |
| A recognized account admin and synthetic vehicles in two accounts | The admin requests the list | The response contains only vehicles from the admin's account |
| A recognized owner or driver and assigned and unassigned vehicles | The user requests the list | The response contains only vehicles assigned to that user in that role and account |
| An authorized user with no visible vehicles | The user requests the list | The response is HTTP 200 with an empty array |
| One visible vehicle with a Redis state and one without it | The user requests the list | Both have a device and only the first includes `live` |
| PostgreSQL, MongoDB and Redis are connected | An operator checks `/actuator/health` | Overall health is UP and the three dependency checks are UP |
| The stack is deployed in QA and PROD | A client calls the gateway with a valid Keycloak token | The endpoint returns the expected synthetic fleet for the authenticated user |

## 5. Test plan

- **Integration:** use synthetic fixtures to verify the list response, account isolation,
  role assignments and the response with and without Redis state.
- **Local:** start the dependencies with Docker Compose, then verify the endpoint and
  Actuator health with the steps documented in the README.
- **QA and PROD:** call the gateway with a demo account token and compare the response with
  the expected fleet. Check that a request without a token returns 401.

## 6. Observability

Use Actuator to identify failing data-store connections. Keep component details available
to operators and exclude credentials and tokens from logs.

## 7. QA and production impact

Supply environment-specific connection settings to `core-api`. Load only synthetic,
environment-scoped demo fixtures. Validate the candidate in QA before promoting its image to
PROD under FTW-47. Roll back through the previous image tag using the FTW-47 runbook.

## 8. Risks and open points

- Confirm the authenticated principal and role mapping with FTW-56 before rollout.
  Local tests can exercise the visibility rules with a test identity.
- Confirm the Redis value format and fields against Confluence 5.3 before writing the
  reader and demo fixtures.
- Gateway validation in both AWS environments depends on FTW-40 and FTW-47.

## 9. Links

- [OpenAPI contract](../packages/contracts/openapi.yaml)
- [PostgreSQL schema](../infra/db/postgres/schema.sql)
- [API gateway spec](FTW-50.md)
- Confluence sections 4.6 (REST contract) and 5.3 (Redis)
