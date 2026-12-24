# FTW-56: CORS per environment and Keycloak resource server in core-api

| Field | Value |
| --- | --- |
| Jira | [FTW-56](https://brunosapedro123.atlassian.net/browse/FTW-56) |
| Owner | Daniel Tumbaco (Backend) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Implemented |
| Course requirement | #5 Security (Keycloak, CORS) and #3 Roles and permissions |
| Product requirement | none (platform security for every user story) |
| Branch | `feature/FTW-56-core-api-security` |

## 1. Context

The API gateway already validates the Keycloak token at the edge (FTW-50). FTW-43 added
`GET /api/v1/vehicles` to `backend/core-api` with a security chain that only covers that one
path (`VehicleListSecurity`). Every new endpoint had to remember to protect itself, the
Keycloak roles were not read, and core-api had no CORS rules.

This task makes core-api check the token by itself (defense in depth), maps the Keycloak roles
to Spring authorities and only allows the web origin of each environment.

Depends on: Confluence 7.1 Keycloak, roles and permission matrix (FTW-8), 4.2 C4 Containers,
4.6 REST API (error format), 6.2 environments, ADR-003 identity, ADR-015 API gateway.

## 2. Requirement

- **Course requirement:** #5 Security: OAuth2 resource server with Keycloak and a strict CORS
  policy per environment. #3 Roles and permissions: the three roles become Spring authorities.
- **Product requirement:** none. Every user story depends on it.
- **In scope:**
  - One stateless security chain for the whole core-api: every route needs a valid Keycloak
    JWT except `/actuator/health` and the public paths of the gateway (`/api/public/**`,
    `/api/osmand`, `/api/positions`), which check their own share token or IMEI.
  - Keycloak realm roles (`realm_access.roles`) mapped to `ROLE_ACCOUNT_ADMIN`,
    `ROLE_VEHICLE_OWNER` and `ROLE_DRIVER`. Other Keycloak roles are ignored.
  - 401 and 403 answered with the `Error` schema of `packages/contracts/components.yaml`.
  - Allowed origins from `CORS_ALLOWED_ORIGINS`, required in QA and PROD.
  - No duplicated CORS headers when the API gateway and core-api both answer CORS.
  - Tests with `spring-security-test`.
- **Out of scope:** per-endpoint RBAC with `@PreAuthorize` (FTW-94, Sprint 5). The
  `can_stop_engine_directly` claim is read by the engine stop work, not here.

## 3. Contract

- **API:** every `/api/**` request needs `Authorization: Bearer <Keycloak JWT>`.

  | Case | Status | Body |
  | --- | --- | --- |
  | No token, bad signature, wrong issuer or expired | 401 + `WWW-Authenticate: Bearer` | `{"code": "UNAUTHORIZED", "message": "..."}` |
  | Valid token without the needed role (used by FTW-94) | 403 | `{"code": "FORBIDDEN", "message": "..."}` |
  | `GET /actuator/health` | 200, no token | `{"status": "UP"}` |
  | `/api/public/**`, `/api/osmand`, `/api/positions` without token | Not 401 (same public list as the gateway) | Defined by the later tasks |

- **Infrastructure:** environment variables of core-api.

  | Variable | Local | QA | PROD |
  | --- | --- | --- | --- |
  | `KEYCLOAK_ISSUER_URI` | `http://localhost:8080/realms/fleetpulse` | `https://qa.<domain>/auth/realms/fleetpulse` | `https://<domain>/auth/realms/fleetpulse` |
  | `KEYCLOAK_JWK_SET_URI` | not used (read from the issuer) | `http://keycloak:8080/auth/realms/fleetpulse/protocol/openid-connect/certs` | same as QA |
  | `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` (default) | `https://qa.<domain>` (required) | `https://<domain>` (required) |

  The gateway and the assistant use the same internal address, with the name
  `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI`. Cloudflare blocks our server when it
  asks for the public one (FTW-260).

  `<domain>` is the domain the professor assigns. In the compose files it comes from
  `PUBLIC_HOSTNAME`.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | No `Authorization` header | `GET /api/v1/vehicles` | 401 with `code = UNAUTHORIZED` |
| 2 | A token the decoder rejects | `GET /api/v1/vehicles` | 401 |
| 3 | A valid Keycloak token | `GET /api/v1/vehicles` | 200 |
| 4 | A token with `realm_access.roles = [ACCOUNT_ADMIN, offline_access]` | It is converted | Authorities are only `ROLE_ACCOUNT_ADMIN`; the principal name is `sub` |
| 5 | Origin `http://localhost:5173` (local) | A CORS preflight to `/api/v1/vehicles` | 200 with `Access-Control-Allow-Origin: http://localhost:5173` |
| 6 | An unknown origin | A CORS preflight | 403 and no `Access-Control-Allow-Origin` |
| 7 | No token | `GET /actuator/health` or a public path of the gateway | Not 401 |
| 8 | QA or PROD profile without `CORS_ALLOWED_ORIGINS` | core-api starts | Startup fails (no open CORS by mistake) |
| 9 | core-api and the gateway both send CORS headers | The browser gets the answer | Only one `Access-Control-Allow-Origin` |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Role converter (criterion 4) and the CORS origin checks (criterion 8) | JUnit 5 | CI on every PR |
| Integration | 401, 200, role mapping, CORS and health on the real filter chain (criteria 1 to 7) | `@SpringBootTest` + MockMvc + `spring-security-test` | CI on every PR |
| Integration | The gateway keeps one `Access-Control-Allow-Origin` when core-api also sends it (criterion 9) | `ApiGatewayApplicationTests` | CI on every PR |
| Manual | Web app in QA and PROD calls the API without CORS errors | Browser dev tools | QA environment |

## 6. Observability (ODD)

- Spring Security logs a rejected token at `DEBUG` (`org.springframework.security`). Turn it
  on in QA only when debugging; never log the token.
- A wave of 401 after a deploy usually means a wrong `KEYCLOAK_ISSUER_URI`; a CORS error in the
  browser means a wrong `CORS_ALLOWED_ORIGINS`.
- `/actuator/health` stays public for the load balancer.

## 7. QA and production impact

- **Validation in QA:** open `https://qa.<domain>`, sign in and load the vehicle list: no CORS
  error in the console. `curl -i https://qa.<domain>/api/v1/vehicles` without a token answers
  401.
- **Promotion to production:** in the weekly `test` → `main` PR (Confluence 6.1), after the QA
  check passes.
- **Configuration per environment:** `CORS_ALLOWED_ORIGINS` is now passed to core-api in
  `infra/compose.qa.yaml` and `infra/compose.prod.yaml`. No new secrets.
- **Rollback:** revert the merge commit of this PR. core-api goes back to the FTW-43 chain.

## 8. Risks and open points

- The final domain is not assigned yet; until then `PUBLIC_HOSTNAME` holds the temporary host.
- Behind the gateway the browser sees the gateway CORS answer; core-api CORS matters when
  core-api is called directly (local development, internal tools).

## 9. Links

- Jira: FTW-56 (blocks FTW-94)
- Confluence: 7.1, 6.2, 4.4, 7.2, 10.4
- Pull request: <link when opened>
