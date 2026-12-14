# FTW-51: Shared Postman workspace with QA and PROD environments

| Field | Value |
| --- | --- |
| Jira | [FTW-51](https://brunosapedro123.atlassian.net/browse/FTW-51) |
| Owner | Bruno Sampedro (Business Analyst) |
| Sprint | Sprint 2 |
| Spec status | Approved |
| Course requirement | #18 Documentation (Postman), #8 Testing |
| Product requirement | none |
| Branch | `feature/FTW-51-postman` |

## 1. Context

During the review, the team tests the API in QA and PROD from a shared Postman workspace.
The REST contract is in `packages/contracts/openapi.yaml` (FTW-16), and `GET /api/v1/vehicles`
exists (FTW-43). The web client `fleetpulse-web` has `directAccessGrantsEnabled: false`, and
it must stay that way.

## 2. Requirement

- **In scope:**
  - a versioned Postman collection with local, QA and PROD environments, without secrets
  - a dedicated Keycloak client for Postman
  - one test per request
  - a README
- **Out of scope:** running the collection in GitHub Actions after each deploy (Sprint 3).

## 3. Contract

### Authentication

- **QA and PROD:** collection-level OAuth 2.0 with **Authorization Code (With PKCE, S256)**,
  using a new public client `fleetpulse-postman`:
  - standard flow only, no direct access grants
  - redirect URIs `https://oauth.pstmn.io/v1/callback` and `https://oauth.pstmn.io/v1/browser-callback`
  - added to `infra/keycloak/realm-fleetpulse.json`

  Realm import skips existing realms, so `docs/devops/keycloak.md` documents a one-time manual
  creation in QA and PROD.
- **Local:** a "Local token" folder uses a password grant on the `fleetpulse-local-cli` client
  described in the root README (check that it exists). It stores the token in the collection
  variable `accessToken`. It is meant for newman runs.

### Files (`apps/e2e/postman/`)

- `fleetpulse.postman_collection.json` (format v2.1):
  - Collection variables: `realm=fleetpulse` and `postmanClientId=fleetpulse-postman`.
  - Collection auth (OAuth 2.0):
    - `authUrl={{keycloakUrl}}/realms/{{realm}}/protocol/openid-connect/auth`
    - `tokenUrl=.../token`
    - scope `openid`
    - token type: access token
  - Folder **Public** (auth: none):
    - `GET {{keycloakUrl}}/realms/{{realm}}/.well-known/openid-configuration`: test 200, and
      `issuer` ends with `/realms/fleetpulse`.
    - `GET {{healthUrl}}`: test 200.
    - `GET {{apiBaseUrl}}/v1/vehicles` without auth: test 401.
  - Folder **Vehicles** (inherits OAuth 2.0): `GET {{apiBaseUrl}}/v1/vehicles`. Tests: 200, the
    body is an array, and every item has `plate` and `device.type`.
  - Folder **Local token**:
    - A token request: POST `grant_type=password`, `client_id={{localCliClientId}}`, and
      `username` and `password` from environment variables. Tests: 200, and the request sets
      `accessToken`.
    - A vehicles request with `Bearer {{accessToken}}`.
- `environments/local.postman_environment.json`:
  - `keycloakUrl=http://localhost:8080`
  - `apiBaseUrl=http://localhost:8081/api`
  - `healthUrl=http://localhost:8081/actuator/health`
  - `localCliClientId=fleetpulse-local-cli`
  - `username` and `password` empty, of type `secret`
- `environments/qa.postman_environment.json`:
  - `domain` placeholder
  - `keycloakUrl=https://qa.{{domain}}/auth`
  - `apiBaseUrl=https://qa.{{domain}}/api`
  - `healthUrl=https://qa.{{domain}}/healthz`
- `environments/prod.postman_environment.json`: the same values without `qa.`.
- `README.md`:
  - how to import the collection and environments, and share the workspace
  - how to get a token with "Get New Access Token"
  - the newman commands
  - export with initial values only, never with tokens or passwords
  - placeholder for the workspace link

  Link this README from the root `README.md`.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The local stack is up | newman runs the **Public** folder with the local environment | All tests pass |
| 2 | Local credentials passed with `--env-var` | newman runs **Local token** | 200, and the vehicles request answers 200 |
| 3 | The QA environment | A member clicks Get New Access Token and runs **Vehicles** | 200 |
| 4 | The repo | The secret scan below runs | No match |

Secret scan: `rg -i '"(password|accessToken|client_secret)"[^}]*"value": *"[^"]' apps/e2e/postman`.

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| API | Criteria 1 and 2 | newman (`pnpm dlx newman run ...`) | Local |
| Manual | Criterion 3 | Postman app | QA and PROD |

## 6. Observability (ODD)

Not applicable.

## 7. QA and production impact

- **Configuration per environment:** the `fleetpulse-postman` client is created once in the QA
  and PROD realms.
- **Rollback:** delete the client.

## 8. Risks and open points

- A re-export from Postman can leak current values.
- The realm JSON is also edited by FTW-46 (a different client block), so the merge is trivial.

## 9. Links

- Jira: FTW-51 · Depends on FTW-16, FTW-43
