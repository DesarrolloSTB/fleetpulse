# FTW-89: Package apps/fleet with Tauri for desktop and Android (QA and PROD)

| Field | Value |
| --- | --- |
| Jira | [FTW-89](https://brunosapedro123.atlassian.net/browse/FTW-89) |
| Owner | Daniel Tumbaco (Frontend) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Approved |
| Course requirement | #3 Web, mobile and desktop with roles |
| Product requirement | none (same login and vehicle list as FTW-46) |
| Branch | `feature/FTW-89-tauri` |

## 1. Context

The professor asks for the web app, a desktop app and an Android app in QA and PROD. Today
only the web app exists: `apps/fleet` (login with Keycloak and the vehicle list, FTW-46),
served under `/app/` by the fleet image (FTW-47).

ADR-023 chose Tauri 2 to package the same React app for desktop and Android. The FTW-25
spike (`spikes/ftw-25/react-tauri`) proved Tauri 2 with React, Vite and pnpm on Windows. The
Keycloak realm already has the public client `fleetpulse-app` for Tauri (FTW-41).

Depends on: ADR-001 (React), ADR-003 (Keycloak), ADR-023 (Tauri), FTW-25 spike, FTW-41
realm, FTW-46 app, FTW-56 CORS.

## 2. Requirement

- **Course requirement:** #3 Web, mobile and desktop: one React code base runs in the browser,
  as a Windows desktop app and as an Android app.
- **In scope:**
  - Tauri 2 project in `apps/fleet/src-tauri/`, built from the same `apps/fleet` code.
  - Desktop build (Windows installer) and Android APK.
  - One build for QA and one for PROD. The API and Keycloak URLs come from build variables
    (`.env.qa.local` and `.env.prod.local`, from the committed `*.example` files).
  - Login with the public client `fleetpulse-app` (authorization code + PKCE S256).
  - The Tauri origins are added to the `fleetpulse-app` client and to the CORS list of
    core-api and the API gateway in QA and PROD.
- **Out of scope:**
  - Background location (phone as GPS) and system notifications: Sprint 5.
  - Download links on the landing page: Sprint 5.
  - Build pipeline for the installers in GitHub Actions: FTW-91.
  - Signed release builds for the Play Store. The APK of this sprint is for the demo.

## 3. Contract

### Infrastructure and tooling

| Path | What it is |
| --- | --- |
| `apps/fleet/src-tauri/` | Rust project of Tauri 2 (`Cargo.toml`, `src/`, `capabilities/`, `icons/`) |
| `apps/fleet/src-tauri/tauri.conf.json` | Base config. Builds the **QA** variant by default |
| `apps/fleet/src-tauri/tauri.prod.conf.json` | Overlay for the **PROD** variant (name and build command) |
| `apps/fleet/src-tauri/gen/android/` | Android project made by `tauri android init` (committed, without build output) |
| `apps/fleet/.env.qa.example`, `.env.prod.example` | Build variables of each variant. Copy to `*.local`, never commit the `*.local` files |

`apps/fleet/package.json` scripts:

| Script | What it does |
| --- | --- |
| `pnpm desktop:dev` | Opens the app in a desktop window with hot reload, against QA |
| `pnpm desktop:qa` / `pnpm desktop:prod` | Windows installer (`.msi` and `.exe`) of QA or PROD |
| `pnpm android:qa` / `pnpm android:prod` | Android debug APK of QA or PROD |

Build variables (Vite reads them at build time, same names as FTW-46):

| Variable | QA | PROD |
| --- | --- | --- |
| `VITE_API_BASE_URL` | `https://qa.<domain>/api` | `https://<domain>/api` |
| `VITE_KEYCLOAK_URL` | `https://qa.<domain>/auth` | `https://<domain>/auth` |
| `VITE_KEYCLOAK_REALM` | `fleetpulse` | `fleetpulse` |
| `VITE_KEYCLOAK_CLIENT_ID` | `fleetpulse-app` | `fleetpulse-app` |

Vite uses `base: "/"` when the Tauri CLI runs it (`TAURI_ENV_PLATFORM` is set) and keeps
`base: "/app/"` for the web image.

### OIDC

The app runs inside the Tauri web view, so its origin is not the web domain:

| Platform | Origin | Redirect URI | Post logout URI |
| --- | --- | --- | --- |
| Windows and Android | `http://tauri.localhost` | `http://tauri.localhost/callback` | `http://tauri.localhost/` |
| Linux and macOS | `tauri://localhost` | `tauri://localhost/callback` | `tauri://localhost/` |
| `pnpm desktop:dev` | `http://localhost:1420` | `http://localhost:1420/callback` | `http://localhost:1420/` |

`infra/keycloak/realm-fleetpulse.json` adds these redirect URIs, web origins and post logout
URIs to `fleetpulse-app`. The code of FTW-46 (`oidcConfig.ts`) already builds the redirect URI
from the origin and the base path, so the React code does not change.

### CORS

`CORS_ALLOWED_ORIGINS` of core-api and the API gateway in `infra/compose.qa.yaml` and
`infra/compose.prod.yaml` adds `http://tauri.localhost` and `tauri://localhost`. QA also adds
`http://localhost:1420` for `pnpm desktop:dev`. `CorsProperties` (FTW-56) already accepts
non-http schemes.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The QA variables in `.env.qa.local` | `pnpm desktop:qa` | A Windows installer "FleetPulse Fleet QA" is made in `src-tauri/target/release/bundle/` |
| 2 | The installed QA desktop app | The user signs in with a QA user | Keycloak QA opens, the app comes back signed in and shows the vehicle list of QA |
| 3 | The PROD variables in `.env.prod.local` | `pnpm desktop:prod`, install, sign in | The app "FleetPulse Fleet" signs in and shows the vehicle list of PROD |
| 4 | Android SDK and NDK installed | `pnpm android:qa` and `pnpm android:prod` | An APK of each variant is made and, installed on a phone or emulator, signs in and shows the list |
| 5 | A signed-in desktop or Android app | The user presses Logout | The Keycloak session ends and the Sign in button shows again |
| 6 | The web image | `pnpm --filter @fleetpulse/fleet build` | The web build still uses `/app/` (FTW-46 and FTW-47 do not change) |
| 7 | The repository | After the PR | No installer, APK, `*.local` file or signing key is committed |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Redirect and logout URIs for the Tauri origins (criteria 2 and 5) | Vitest | CI on every PR |
| Unit | Existing FTW-46 tests still pass (criterion 6) | Vitest and Testing Library | CI on every PR |
| Manual | Desktop QA and PROD: install, sign in, list, logout (criteria 1, 2, 3, 5) | Windows | Local, against QA and PROD |
| Manual | Android QA and PROD: install APK, sign in, list, logout (criteria 4 and 5) | Phone or emulator | Local, against QA and PROD |
| Manual | `git status` after the builds shows no binaries (criterion 7) | Git | Local |

## 6. Observability (ODD)

- Same logs as FTW-46: `console.warn` for config problems and `console.error` for failed API
  calls (never the token). In `pnpm desktop:dev` they show in the web view dev tools.
- Sentry is not wired yet in the frontend (open point in Confluence 9).

## 7. QA and production impact

- **Validation in QA:** install the QA desktop app and the QA APK, sign in with a QA user, check
  the vehicle list and log out.
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check passes.
  Then build the PROD variants and attach them to the GitHub release.
- **Configuration per environment:**
  - Redeploy core-api and the API gateway with the new `CORS_ALLOWED_ORIGINS`.
  - Keycloak `--import-realm` skips a realm that already exists. In QA and PROD, add the redirect
    URIs, web origins and post logout URIs of section 3 to `fleetpulse-app` once in the admin
    console.
  - No secrets: `fleetpulse-app` is a public client. The Android signing key (when added) stays
    out of the repository.
- **Rollback:** uninstall the app. Removing the Tauri origins from CORS and Keycloak does not
  affect the web app.

## 8. Risks and open points

- The CSP of the web view is off (`csp: null`, as in the spike) because the API domain is only
  known at build time. To do with FTW-91: build the CSP from the build variables.
- The APK of this sprint is a debug build (`--debug`), so it installs without a signing key.
  A signed release APK (keystore in GitHub secrets) comes with FTW-91.
- QA and PROD use the same application id (`com.fleetpulse.fleet`), so only one of them can be
  installed on a computer or a phone at a time. Uninstall one before installing the other.

## 9. Links

- Jira: FTW-89 · Depends on FTW-25, FTW-41, FTW-46, FTW-56 · Next: FTW-91 (Tauri pipeline)
- ADR: `docs/adr/ADR-023-tauri-packaging.md`
- Pull request: <link when opened>
