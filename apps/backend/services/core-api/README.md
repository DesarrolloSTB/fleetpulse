# Core API

Business core of FleetPulse: Java 21 and Spring Boot 4.1.3. It sits behind the API gateway
(FTW-50) and serves the REST API of `packages/api-contract/openapi.yaml` (Confluence 4.6).

## What is inside

| Package | Contains | Task |
| --- | --- | --- |
| `com.fleetpulse.coreapi.domain.vehicle` | Pure domain models (`VehicleSummary`, `GpsDeviceInfo`, `LiveState`) | FTW-43, FTW-129 |
| `com.fleetpulse.coreapi.application` | Use cases and outbound ports (`ListVisibleVehiclesUseCase`, `VehicleCatalogPort`, `LiveStatePort`) | FTW-43, FTW-129 |
| `com.fleetpulse.coreapi.adapters` | Web (`in/web`), JDBC/Redis (`out/persistence`, `out/redis`), Spring wiring (`config`), and Keycloak resource server (`security`) | FTW-43, FTW-56, FTW-129 |

| Endpoint | Token | Notes |
| --- | --- | --- |
| `GET /api/v1/vehicles` | Yes | Vehicles the user can see, with `live` when Redis has a state |
| `GET /actuator/health` | No | For the load balancer; components only with the `local` profile |
| `/api/public/**`, `/api/osmand`, `/api/positions` | No | Public in the contract and in the gateway; each endpoint checks its own share token or IMEI (later tasks) |
| Any other `/api/**` route | Yes | Protected by default, even before it exists |

Specs: [`docs/specs/FTW-43.md`](../../../../docs/specs/FTW-43.md), [`docs/specs/FTW-56.md`](../../../../docs/specs/FTW-56.md) and [`docs/specs/FTW-57.md`](../../../../docs/specs/FTW-57.md).

## What changed with FTW-56 and why

### What the Jira card asks

FTW-56 "CORS per environment and Keycloak Resource Server in core-api":

1. core-api checks the Keycloak token by itself, with the issuer of each environment. The API
   gateway already checks it (FTW-50); checking it again inside core-api is defense in depth:
   a request that skips the gateway is still rejected.
2. The Keycloak roles `ACCOUNT_ADMIN`, `VEHICLE_OWNER` and `DRIVER` become Spring authorities.
3. CORS allows only the web origin of each environment, read from an environment variable:
   local `http://localhost:5173`, QA `https://qa.<domain>`, PROD `https://<domain>`.
4. `GET /api/v1/vehicles` without a token answers 401.
5. Tests with `spring-security-test`: 401 without a token, 200 with a token.

Definition of done: the web app in QA and PROD calls the API without CORS errors, and a request
without a token is rejected.

### Code that was removed: `vehicle/VehicleListSecurity.java`

| | Before (FTW-43, PR #22) | Now (FTW-56) |
| --- | --- | --- |
| File | `vehicle/VehicleListSecurity.java` (deleted, 20 lines) | `security/SecurityConfig.java` |
| Routes that need a token | only `GET /api/v1/vehicles` | every `/api/**` route, and any new endpoint by default |
| Routes open without token | all the others | `/actuator/health`, `/api/public/**`, `/api/osmand`, `/api/positions` |
| Keycloak roles | not read | `ROLE_ACCOUNT_ADMIN`, `ROLE_VEHICLE_OWNER`, `ROLE_DRIVER` |
| 401 / 403 body | empty | JSON `Error` of the contract |
| CORS | none | origins from `CORS_ALLOWED_ORIGINS` |

- **What it did:** it was a small Spring Security chain with
  `securityMatcher(VehicleListController.PATH)`. It asked for a Keycloak token only on the
  vehicle list. The rest of core-api had no token check.
- **Why it was removed:** FTW-56 needs one chain for every route (`anyRequest()`). Spring
  Security does not start with a chain for one path and a chain for all paths at the same time
  (`UnreachableFilterChainException`). So the old chain is deleted in the same commit that adds
  the new one.
- **Where its job is now:** `security/SecurityConfig.java` covers the vehicle list too, with the
  same rules as before (stateless, Keycloak JWT) plus roles, JSON errors and CORS.
- **What did not change for FTW-43:** `VehicleListController`, `VehicleQuery`,
  `VehicleListTests` and `VehicleQueryTests` are the same and their tests pass.
  `GET /api/v1/vehicles` answers 401 without a token and 200 with a token, with the same list:
  the user comes from `sub` and the role from the database, as before. The local walkthrough of
  the root README (PR #23) still works.

### Three changes that are not written in the card, and why they are needed

The card does not name these three changes, but without them FTW-56 would break the contract or
fail its definition of done.

1. **401 and 403 answer with JSON** (`ApiErrorWriter`, `JsonAuthenticationEntryPoint`,
   `JsonAccessDeniedHandler`). `packages/api-contract/openapi.yaml` (Confluence 4.6) says every
   error uses the `Error` format (`code`, `message`). Spring's default 401 has an empty body, so
   without this change core-api would not follow the contract.
2. **The public paths of the gateway stay open in core-api** (`SecurityConfig.PUBLIC_PATHS`).
   The contract (`paths/public.yaml`, `paths/devices.yaml`) and the gateway
   (`fleetpulse.gateway.security.public-paths`) let `/api/public/**`, `/api/osmand` and
   `/api/positions` through without a Keycloak token: the customer tracking link and the GPS
   devices have no Keycloak user. Without this change, core-api would answer 401 to them when
   they are built.
3. **The API gateway removes duplicated CORS headers** (`DedupeResponseHeader` in
   `apps/backend/services/api-gateway/src/main/resources/application.yml`). Now the gateway and core-api both
   answer CORS. With two copies of `Access-Control-Allow-Origin` the browser rejects the answer
   with a CORS error, which is exactly what the definition of done forbids.

Still to do in later tasks: the contract also marks `/v1/plans`, `/v1/signup` and
`/v1/webhooks/payments` as public. They are not open yet in the gateway or in core-api (the
endpoints do not exist). The task that builds them must add them to both public lists. The
`/api/v1/tracker/**` route already exists: the API gateway sends it to gps-gateway without a
Keycloak token, and gps-gateway checks the tracker token. Rules per endpoint with `@PreAuthorize`
come with FTW-94.

## Run it locally

The full walkthrough (start the stack, create a demo user, seed vehicles and open the list) is
[Run locally](../../../../README.md#run-locally) in the root README. To run only core-api:

```bash
docker compose -f infra/compose.yaml up -d postgres mongodb redis keycloak
export SPRING_PROFILES_ACTIVE=local SERVER_PORT=8083
export KEYCLOAK_ISSUER_URI=http://localhost:8080/realms/fleetpulse
./gradlew :services:core-api:bootRun
curl -fsS http://localhost:8083/actuator/health
```

On Windows PowerShell set each variable with `$env:NAME = "value"` before `.\gradlew.bat`.

## Security (FTW-56)

The API gateway checks the Keycloak token first (FTW-50). core-api checks it again (defense in
depth), so a request that skips the gateway is still rejected.

- **Token:** every route needs `Authorization: Bearer <JWT>` signed by the Keycloak realm
  `fleetpulse`, except `/actuator/health` and the public paths of the gateway (`/api/public/**`,
  `/api/osmand`, `/api/positions`). The signature keys come from the issuer, or from
  `KEYCLOAK_JWK_SET_URI` in QA and PROD (inside the Docker network).
- **Roles:** the realm roles in `realm_access.roles` become Spring authorities:
  `ACCOUNT_ADMIN` → `ROLE_ACCOUNT_ADMIN`, `VEHICLE_OWNER` → `ROLE_VEHICLE_OWNER`,
  `DRIVER` → `ROLE_DRIVER`. Other Keycloak roles (`offline_access`, `default-roles-fleetpulse`)
  are ignored. The principal name is the Keycloak user id (`sub`). Rules per endpoint with
  `@PreAuthorize` come with FTW-94.
- **Errors:** the body follows the `Error` schema of 4.6.

  | Status | When | Body |
  | --- | --- | --- |
  | 401 | No token, bad signature, wrong issuer or expired token | `{"code":"UNAUTHORIZED","message":"..."}` |
  | 403 | Valid token, but the role does not allow the action | `{"code":"FORBIDDEN","message":"..."}` |

- **No session:** the API is stateless. There is no login form, HTTP Basic, cookie or CSRF token.

### Settings per environment

| Variable | Local | QA | PROD |
| --- | --- | --- | --- |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8080/realms/fleetpulse` | `https://qa.<domain>/auth/realms/fleetpulse` | `https://<domain>/auth/realms/fleetpulse` |
| `KEYCLOAK_JWK_SET_URI` | not needed | `http://keycloak:8080/auth/realms/fleetpulse/protocol/openid-connect/certs` | same as QA |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` (default) | `https://qa.<domain>` | `https://<domain>` |

`<domain>` is the domain the professor assigns; the QA and PROD compose files build these
values from `PUBLIC_HOSTNAME`.

### CORS

Only the origins in `CORS_ALLOWED_ORIGINS` (comma separated) may call `/api/**` from a browser,
with credentials and the `Authorization`, `Content-Type` and `X-Request-Id` headers. A preflight
from any other origin gets 403.

In QA and PROD the variable has no default: if it is missing, empty, `*` or not a valid
origin (`scheme://host[:port]`), core-api does not start. Tauri origins such as
`tauri://localhost` are accepted (FTW-89). This keeps an open CORS policy out of the servers.

The API gateway also answers CORS. It keeps one copy of each CORS header
(`DedupeResponseHeader`), so the browser never sees the same header twice.

### Check it by hand

```bash
API=http://localhost:8083
curl -i $API/api/v1/vehicles                         # 401 with {"code":"UNAUTHORIZED",...}
curl -i $API/api/v1/vehicles -H "Authorization: Bearer $TOKEN"   # 200 (token of the demo user)
curl -i -X OPTIONS $API/api/v1/vehicles \
  -H "Origin: http://localhost:5173" -H "Access-Control-Request-Method: GET"   # 200 + Access-Control-Allow-Origin
curl -i -X OPTIONS $API/api/v1/vehicles \
  -H "Origin: https://evil.example" -H "Access-Control-Request-Method: GET"    # 403
```

## Hexagonal rules (FTW-57)

The layers above are checked by ArchUnit on every build (`./gradlew build`, also in the CI job
**Backend (Gradle)** of every PR to `dev`, `test` and `main`). If a rule breaks, the build fails.
Decision: ADR-016 and ADR-029. Diagram: Confluence *4.4 C4 Components*, section
"Hexagonal view of the Core API".

```text
adapters.in.web ──► application.usecase ──► application.port.out (interfaces) ◄── adapters.out.*
                           │                         │
                           └──────────► domain ◄─────┘        adapters.config wires it with @Bean
```

| # | Rule (`architecture/HexagonalRules.java`) | Where to put new code |
| --- | --- | --- |
| R1 | `domain` uses no Spring, JPA, Hibernate, Jackson, MongoDB, Lettuce or AWS class | Entities and rules as plain Java records or classes |
| R2 | `domain` does not use `application` or `adapters` | |
| R3 | `application` uses none of the frameworks of R1 (no `@Service`, no `@Transactional`) | Create the use case with `@Bean` in `adapters.config` |
| R4 | `application` does not use `adapters` | Call the outside through a port |
| R5 | Every class in `application.port` is an interface | One small port per need (`VehicleCatalogPort`, `LiveStatePort`) |
| R6 | Adapters (`in`, `out`, `security`, `config`) do not use each other | A new store (Redis, MongoDB, DynamoDB) is a new class in `adapters.out.<store>` that implements a port |

Try it: add `import jakarta.persistence.Entity;` and `@Entity` to
`domain/vehicle/VehicleSummary.java`, run the tests, and the build fails with
`Architecture Violation ... is annotated with <jakarta.persistence.Entity>`. Undo the change.
An unused `import` alone is not enough: Java drops it when it compiles, and ArchUnit reads the
compiled classes.

## Tests

```bash
./gradlew :services:core-api:test
```

| Test | Checks |
| --- | --- |
| `adapters/out/persistence/JdbcVehicleCatalogAdapterTests` | Who sees which vehicle (admin, owner, driver, other account) |
| `application/usecase/ListVisibleVehiclesUseCaseTest` | The use case joins each vehicle with its live state, without Spring |
| `adapters/in/web/VehicleListTests` | Response shape, optional `live`, 401 without or with a bad token |
| `adapters/security/ApiSecurityTests` | 401 with the JSON body on any `/api/**` route, 200 with a token, role mapping through the real chain |
| `adapters/security/KeycloakRolesConverterTests` | Only the three FleetPulse roles become authorities |
| `adapters/security/CorsTests` | Allowed origin, unknown origin, and the startup checks of `CORS_ALLOWED_ORIGINS` |
| `adapters/security/HealthIsPublicTests` | `/actuator/health` without a token; other actuator endpoints closed |
| `architecture/HexagonalArchitectureTest` | The six hexagonal rules R1–R6 on the production classes (FTW-57) |
| `architecture/HexagonalRulesCatchViolationsTest` | The rules really fail on broken classes (`architecture/fixture`, test sources only) |

The tests replace the Keycloak decoder with a mock or use `jwt()` from `spring-security-test`,
so they need no Keycloak, PostgreSQL (H2 in memory) or Docker.
