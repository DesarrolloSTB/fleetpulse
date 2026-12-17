# FTW-46: Login with Keycloak and the vehicle list in apps/fleet

| Field | Value |
| --- | --- |
| Jira | [FTW-46](https://brunosapedro123.atlassian.net/browse/FTW-46) |
| Owner | Daniel Tumbaco (Frontend) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Implemented |
| Course requirement | #2 React web frontend, #5 Security (Keycloak), #15 Architectures (MVVM) |
| Product requirement | none (first screen used by every fleet user story) |
| Branch | `feature/FTW-46-fleet-login-vehicles` |

## 1. Context

`apps/fleet` is a placeholder: one title and one button. The backend is ready:

- Keycloak realm `fleetpulse` with the public client `fleetpulse-web` (FTW-41, PKCE S256).
- `GET /api/v1/vehicles` in core-api (FTW-43), behind the API gateway (FTW-50) and protected
  by the Keycloak resource server (FTW-56).
- The fleet image serves `/app/config.json` at runtime (FTW-47).

This task adds the login with Keycloak and the vehicle list, so a user can sign in and see the
vehicles of their account from the web app.

Depends on: ADR-001 (React), ADR-003 (Keycloak), ADR-016 (MVVM in the React apps),
ADR-021 (Vitest), FTW-23 (frontend libraries), FTW-25 spike, FTW-16 contract, FTW-47 spec.

## 2. Requirement

- **Course requirement:**
  - #2 React web frontend: the fleet app gets its first real screen.
  - #5 Security: OIDC login with Keycloak (authorization code + PKCE). The access token is sent
    to the API as `Authorization: Bearer <token>`.
  - #15 Architectures: MVVM. The view only draws, the view model hook holds the logic, the
    service talks to the API.
- **In scope:**
  - Login and logout with Keycloak (realm `fleetpulse`, client `fleetpulse-web`).
  - Vehicle list screen with TanStack Query: plate, model, device type, online or not, speed and
    time of the last position. Loading, empty and error states.
  - API and Keycloak URLs per environment (local, QA, PROD) from the runtime config of FTW-47 or
    from `VITE_*` variables.
  - Vite `base: "/app/"` (agreed in FTW-47) and the local redirect URI `/app/callback`.
  - Unit tests with Vitest and Testing Library.
- **Out of scope:**
  - Live map, forms with React Hook Form, design system (Sprint 3, FTW-54).
  - Zustand: there is no shared UI state yet, so it is not added.
  - Desktop and Android packaging (FTW-89).
  - Role-based screens (`@PreAuthorize` in the backend is FTW-94).

## 3. Contract

### API

`GET {apiBaseUrl}/v1/vehicles` with `Authorization: Bearer <access token>`.

- `200`: array of `Vehicle` (`packages/contracts/components.yaml`): `id`, `plate`, `model`,
  `device { imei, type, ownership, installationStatus }` and `live` (absent when the device
  never reported) with `online`, `speed` (km/h) and `recordedAt`.
- `401`: missing or expired token. The app asks the user to sign in again.
- Any other error: error state with a retry button.

### Runtime configuration (shared with FTW-47)

Before the first render the app reads `/app/config.json` (`cache: "no-store"`). The file is
optional. Each field is resolved in this order:

1. A non-empty value in `config.json` (URLs must be absolute).
2. The `VITE_*` variable.
3. A same-origin default.

| Field | `VITE_*` variable | Default |
| --- | --- | --- |
| `apiBaseUrl` | `VITE_API_BASE_URL` | `<origin>/api` |
| `keycloakUrl` | `VITE_KEYCLOAK_URL` | `<origin>/auth` |
| `keycloakRealm` | `VITE_KEYCLOAK_REALM` | `fleetpulse` |
| `keycloakClientId` | `VITE_KEYCLOAK_CLIENT_ID` | `fleetpulse-web` |

Local values are in `apps/fleet/.env.example` (copy it to `apps/fleet/.env.local`).

### OIDC

- Authority: `{keycloakUrl}/realms/{keycloakRealm}`.
- Redirect URI: `<origin>/app/callback`. Post logout redirect: `<origin>/app/`.
- Scope: `openid profile email`. Library: `oidc-client-ts` with `react-oidc-context`.
- `infra/keycloak/realm-fleetpulse.json`: the `fleetpulse-web` redirect URIs change from
  `/callback` to `/app/callback`. In QA and PROD the realm already exists, so the URI is added
  once in the admin console (FTW-47 runbook, step 7).

### UI (MVVM)

| Layer | File |
| --- | --- |
| Model | `src/model/vehicle.ts` (types from the contract), `src/services/vehicleService.ts` |
| View model | `src/auth/useSession.ts`, `src/features/vehicles/useVehicleList.ts`, `vehicleRow.ts` |
| View | `src/auth/LoginView.tsx`, `src/features/vehicles/VehicleListView.tsx`, `src/App.tsx` |

States of the vehicle list: `loading`, `error` (with Retry), `unauthorized` (with Sign in
again), `empty` and `ready` (table).

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A user without a session | They open `/app/` | They see the Sign in button |
| 2 | The Sign in button | They sign in with Keycloak | They come back to `/app/` signed in, with their name and a Logout button |
| 3 | A signed-in user | The list loads | The request has `Authorization: Bearer <token>` |
| 4 | Vehicles with and without `live` | The list is shown | Each row shows plate, model, device type, Online / Offline / No data, speed and last position time |
| 5 | The API is slow | The list loads | "Loading vehicles…" is shown |
| 6 | The account has no vehicles | The list loads | "No vehicles yet." is shown |
| 7 | The API fails | The list loads | An error and a Retry button are shown |
| 8 | The token expired (401) | The list loads | "Your session expired" and a Sign in again button are shown |
| 9 | A signed-in user | They press Logout | Keycloak ends the session and they come back to `/app/` |
| 10 | `config.json` with values | The app starts | Those values win over `VITE_*` and the defaults |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Config resolution order (criterion 10) | Vitest | CI on every PR |
| Unit | Vehicle to row mapping (criterion 4) | Vitest | CI on every PR |
| Unit | Bearer header and errors of the service (criteria 3 and 8) | Vitest | CI on every PR |
| Unit | View states (criteria 5 to 8) | Vitest and Testing Library | CI on every PR |
| Manual | Login, list and logout (criteria 1, 2 and 9) | Browser | Local, then QA and PROD |

## 6. Observability (ODD)

- Config problems (missing or invalid `config.json`) are logged with `console.warn`.
- Failed API calls are logged with `console.error` (method, URL and status), never the token.
- Sentry is not wired yet in the frontend (open point in Confluence 9).

## 7. QA and production impact

- **Validation in QA:** open `https://qa.<domain>/app/`, sign in with a QA user, check the list
  and log out. `GET /app/config.json` shows the QA URLs.
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check passes.
- **Configuration per environment:** `PUBLIC_API_URL` and `PUBLIC_KEYCLOAK_URL` in the host
  `.env` (FTW-47). Add `https://<host>/app/callback` to `fleetpulse-web` in the Keycloak admin
  console of QA and PROD once. No secrets: `fleetpulse-web` is a public client.

## 8. Links

- Jira: FTW-46 · Depends on FTW-41, FTW-43, FTW-47, FTW-56 · Next: FTW-89 (Tauri), FTW-94
