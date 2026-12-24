# FTW-91: Tauri build pipeline (Windows and Android) per environment

| Field | Value |
| --- | --- |
| Jira | [FTW-91](https://brunosapedro123.atlassian.net/browse/FTW-91) |
| Owner | Bruno Sampedro (DevOps/SRE) |
| Sprint | Sprint 5 |
| Spec status | Draft |
| Course requirement | #3 Multiplatform, #8 CI/CD |
| Product requirement | none |
| Branch | `feature/FTW-91-tauri-release-pipeline`, `fix/FTW-91-installer-terms`, `feature/FTW-91-linux-macos` |

## 1. Context

FTW-89 packaged the fleet app (`apps/web`) with Tauri 2 for Windows and Android.
The only builds so far were made by hand on a laptop and uploaded to the pre-release
`fleet-v0.1.0-local`, which points to a local stack (`localhost`), so nobody else can use it.

QA (`https://qa.fleetpulse.systems`) is ready for the apps. This was checked on 2026-12-10:

- Keycloak accepts the client `fleetpulse-app` with `http://tauri.localhost/callback`,
  and the login page shows the *Register* link.
- The CORS of the token endpoint and of `/api` allows the origin `http://tauri.localhost`.

Nothing on the server has to change for this task. Depends on ADR-023 (Tauri packaging),
`docs/devops/tauri.md` and FTW-89.

## 2. Requirement

- **Course requirement:** #3 and #8. Every merge to `test` produces installable desktop and
  Android builds that point to QA, with no manual step.
- **In scope:**
  - A GitHub Actions workflow `.github/workflows/release-apps.yml` that builds the Windows
    installers (`-setup.exe`, `.msi`) and a signed Android APK. Only `main` publishes them in
    a GitHub Release; on `test` they are workflow artifacts, kept 14 days.
  - The Windows installer shows the terms (`src-tauri/TERMS.txt`), the install location and the
    Start menu folder.
  - Push to `test` builds the QA variant. Push to `main` builds the PROD variant.
  - The APK of QA is also sent to Firebase App Distribution (group `qa-testers`) when the
    Firebase secrets exist.
  - Installers for Linux (`.deb`, `.rpm`, `.AppImage`, built on Ubuntu 22.04) and macOS (one
    `.dmg` for Intel and Apple Silicon, ad-hoc signature), and an unsigned `.ipa` for iOS.
  - Different app identifiers for QA and PROD, so both can be installed on one phone.
  - Real domains in `.env.qa.example` and `.env.prod.example`.
- **Out of scope:**
  - The default Keycloak role for self-registered users (new task: decide the role, then
    change `realm-fleetpulse.json` and the QA realm with `kcadm.sh`).
  - Auto-update (Tauri updater plugin), code signing with a paid certificate (Windows, Apple notarization, iOS), TestFlight, and the phone as GPS on iOS.
  - Committing `Cargo.lock` (no Rust toolchain on the dev laptop yet; `Cargo.toml` already
    pins `tauri` and `tauri-build` with `=`).
  - Deleting the old `fleet-v0.1.0-local` pre-release (the owner does it by hand once the
    first QA release exists).

## 3. Contract

### Trigger

```yaml
on:
  push:
    branches: [test, main]
    paths:
      - 'VERSION'
      - 'apps/web/**'
      - 'packages/**'
      - 'packages/api-contract/**'
      - 'pnpm-lock.yaml'
      - 'pnpm-workspace.yaml'
      - 'turbo.json'
      - '.github/workflows/release-apps.yml'
  workflow_dispatch:
```

`concurrency: release-apps-${{ github.ref }}`, `cancel-in-progress: false`.
Top-level `permissions: contents: read`; only `prepare`, `installers`, `android` and `publish`
get `contents: write` (needed by `gh release`). `prepare` has
`if: github.ref == 'refs/heads/test' || github.ref == 'refs/heads/main'`, so a manual run from
any other branch does nothing (it never publishes unmerged code as QA). Jobs that call `gh`
without a checkout set `GH_TOKEN: ${{ github.token }}` and `GH_REPO: ${{ github.repository }}`. Every action is pinned to the
same full commit SHA the other workflows use (`ci.yml`, `deploy.yml`). No new third-party
action: releases use the `gh` CLI, Firebase uses `npx firebase-tools@15.39.0`.

### Variants

| Branch | Environment | Origin | Identifier | Product name | Version | Release tag | Release type |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `test` | `qa` | `https://grupo1qa.programacionwebuce.net` | `com.fleetpulse.fleet.qa` | FleetPulse Fleet QA | `<MAJOR>.<MINOR>.<run_number>` from `VERSION` | `fleet-qa-v<version>` (label only) | none: workflow artifacts |
| `main` | `prod` | `https://grupo1prod.programacionwebuce.net` | `com.fleetpulse.fleet` | FleetPulse Fleet | `VERSION` | `fleet-v<version>` | release (job fails if the tag already exists) |

The origins can be overridden with the repository variables `FLEET_ORIGIN_QA` and
`FLEET_ORIGIN_PROD`. Tauri derives the Android `versionCode` from the version
(`major * 1000000 + minor * 1000 + patch`), so it grows with every QA run.
`shortcut: QA patch = run_number, wrong after 999 runs of this workflow; then bump MINOR in VERSION.`

### Jobs

1. **`prepare`** (ubuntu): reads `VERSION`, computes environment, origin, version, tag and
   product name (outputs). On `main` only, `gh release view "$TAG"`: a published release with that tag
   fails the job (never overwrite a release); an existing draft is reused (a re-run keeps the
   same `run_number`, and GitHub allows several drafts with one tag name); otherwise it creates
   the **draft**:
   `gh release create "$TAG" --draft --target "$GITHUB_SHA" --title ... --notes ...`.
2. **`installers`** (matrix: windows-latest, ubuntu-22.04, and macos-latest for macOS and iOS; needs prepare): checkout, pnpm, Node from `.node-version`,
   `pnpm install --frozen-lockfile`, `pnpm turbo run build --filter=@fleetpulse/fleet^...`
   (builds `@fleetpulse/ui` and the contracts), writes `apps/web/.env.<mode>.local`,
   patches the Tauri config (below), runs `pnpm --filter @fleetpulse/fleet exec tauri build` with the bundles of each system,
   renames the files and uploads them as the artifact `<system>-installers` and, on `main`, with
   `gh release upload "$TAG" --clobber`. The old `bundle` folder of the Rust cache is deleted before the build.
3. **`android`** (ubuntu-latest, `environment: <env>`, needs prepare): same JS setup, JDK 21
   (`actions/setup-java`), `NDK_HOME=$ANDROID_NDK_LATEST_HOME`,
   `rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android`,
   `.env` + config patch. The Tauri commands run with `working-directory: apps/web`
   (the root `package.json` has no `tauri` script): `pnpm tauri android init --ci`,
   `pnpm tauri android build --apk --ci --target aarch64 armv7 x86_64` (release, unsigned,
   output `src-tauri/gen/android/app/build/outputs/apk/universal/release/app-universal-release-unsigned.apk`),
   then `zipalign -p 4` and `apksigner sign --ks-pass env:ANDROID_KEYSTORE_PASSWORD --key-pass env:ANDROID_KEY_PASSWORD`
   with the newest `$ANDROID_HOME/build-tools/*`, `apksigner verify`, upload to the release on `main` and
   always as a workflow artifact (`actions/upload-artifact`, already pinned) for `publish`.
   The keystore is decoded to `$RUNNER_TEMP` and deleted in a final `if: always()` step.
5. **Rust cache** in both build jobs: `actions/cache` (already pinned) on `~/.cargo/registry`,
   `~/.cargo/git` and `apps/web/src-tauri/target`, key
   `<os>-<job>-${{ hashFiles('apps/web/src-tauri/Cargo.toml') }}`.
4. **`publish`** (ubuntu, `environment: <env>`, needs installers and android): smoke check of
   the target environment (`<origin>/app/` answers 200 and
   `<origin>/auth/realms/fleetpulse/.well-known/openid-configuration` answers 200), then
   `gh release edit "$TAG" --draft=false` on `main`. For QA, if `FIREBASE_SERVICE_ACCOUNT` and
   `FIREBASE_ANDROID_APP_ID_QA` are set: download the APK artifact (`actions/download-artifact`) and
   `npx firebase-tools@15.39.0 appdistribution:distribute <apk> --app "$APP_ID" --groups qa-testers --release-notes "<tag> <sha>"`
   with `GOOGLE_APPLICATION_CREDENTIALS` pointing to the secret written to `$RUNNER_TEMP`.
   Missing Firebase secrets: a `::notice::` and the step is skipped, never a failure.
   `secrets.*` cannot be read in a step `if:`, so every secret is mapped into `env:` and
   tested in the shell (`[ -n "$FIREBASE_SERVICE_ACCOUNT" ]`). The service account file is
   deleted in an `if: always()` step.

If an `installers` run (except iOS) or `android` fails on `main`, the release stays a draft and is never published.

### Config patch (both build jobs)

One inline `node -e` step edits `apps/web/src-tauri/tauri.conf.json` in the
runner: it sets `version`, and for PROD merges `tauri.prod.conf.json` (`productName`,
`identifier`, `build.beforeBuildCommand`, `bundle.windows.wix.upgradeCode`; a deep merge). Editing the file, instead of passing `--config`,
keeps `tauri android init` and `tauri android build` on the same identifier.

### Build variables (`.env.<mode>.local`, written by the workflow)

```
VITE_API_BASE_URL=<origin>/api
VITE_KEYCLOAK_URL=<origin>/auth
VITE_KEYCLOAK_REALM=fleetpulse
VITE_KEYCLOAK_CLIENT_ID=fleetpulse-app
VITE_SENTRY_DSN=${{ vars.FLEET_SENTRY_DSN }}   # empty: Sentry off
VITE_SENTRY_ENVIRONMENT=<env>-app
```

### Secrets and variables

| Name | Kind | Scope | Used by |
| --- | --- | --- | --- |
| `ANDROID_KEYSTORE_BASE64` | secret | environment `qa` / `prod` | android |
| `ANDROID_KEYSTORE_PASSWORD` | secret | environment | android |
| `ANDROID_KEY_ALIAS` | variable | environment | android |
| `ANDROID_KEY_PASSWORD` | secret | environment | android |
| `FIREBASE_SERVICE_ACCOUNT` | secret (JSON) | environment `qa` | publish (optional) |
| `FIREBASE_ANDROID_APP_ID_QA` | variable | environment `qa` | publish (optional) |
| `FLEET_ORIGIN_QA`, `FLEET_ORIGIN_PROD`, `FLEET_SENTRY_DSN` | variable | repository | prepare / build (optional) |

The android job fails with a clear `::error::` naming the missing secret when the keystore
secrets are absent. No keystore, password or JSON key is ever written inside the repository.

### Files that change

| Path | Change |
| --- | --- |
| `.github/workflows/release-apps.yml` | new |
| `apps/web/src-tauri/tauri.conf.json` | `identifier` → `com.fleetpulse.fleet.qa`; fixed `bundle.windows.wix.upgradeCode` (new GUID for QA) |
| `apps/web/src-tauri/tauri.prod.conf.json` | add `"identifier": "com.fleetpulse.fleet"` and its own `bundle.windows.wix.upgradeCode` (another GUID), so the Windows MSI of QA and PROD do not replace each other (both share `mainBinaryName`) |
| `apps/web/.env.qa.example`, `.env.prod.example` | real domains |
| `apps/web/README.md` (section 5), `docs/devops/tauri.md` (sections 5 and 6) | how the pipeline works, secrets, keystore, Firebase setup; `pnpm tauri android init` again after switching between QA and PROD locally |
| `docs/specs/FTW-91.md` | this spec |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The keystore secrets exist in environment `qa` | A PR from `dev` that changes `apps/web` is merged into `test` | The run has the artifacts `Windows-installers` (`-setup.exe`, `.msi`), `Linux-installers` (`.deb`, `.rpm`, `.AppImage`), `macOS-installers` (`.dmg`), `iOS-installers` (unsigned `.ipa`) and `android-apk` (signed `.apk`), and no GitHub Release is created |
| 1b | `VERSION` is new | `test` is merged into `main` | The release `fleet-v<VERSION>` appears with the installers of the three systems and the signed `.apk` |
| 1c | The `-setup.exe` | The user opens it | It shows welcome, terms, install location, Start menu folder, progress and finish |
| 1d | The app on Linux or macOS | The user signs in | Keycloak returns to `http://tauri.localhost/callback`, the app opens it as `tauri://localhost/callback` and is signed in |
| 2 | The QA build is installed on Windows and on Android | The user opens the app and taps *Sign in* | The Keycloak page of `qa.fleetpulse.systems` opens, *Register* creates an account and the app returns signed in |
| 3 | An older QA APK is installed | The newer APK is installed | Android updates it in place (same signature, higher `versionCode`) |
| 4 | Both QA and PROD builds | Both are installed on one phone or one Windows PC | They live side by side (different identifiers and WiX upgrade codes) |
| 4b | A manual run (`workflow_dispatch`) from a branch other than `test` or `main` | The workflow runs | Nothing is built or published |
| 4c | A failed run is re-run | `prepare` runs again | It reuses the same draft; no second draft appears |
| 5 | One of the build jobs fails | The workflow ends | The release is still a draft; nothing is published |
| 6 | QA is down | The publish job runs | The smoke check fails and the release stays a draft |
| 7 | Firebase secrets exist | The QA build ends | The testers of `qa-testers` get an e-mail with the new build |
| 8 | Any run | Someone checks the repository | No keystore, password, `.env.*.local` or service account JSON is committed |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | The existing `oidcConfig` tests (Tauri redirect URIs) still pass | Vitest | CI on every PR |
| Static | Workflow syntax and expressions | `actionlint` (Docker image `rhysd/actionlint`) | Local, before the PR |
| Manual | Criteria 1 to 8 on Windows 11 and an Android phone or emulator (API 34) | Checklist of 8.1 | QA after the merge to `test` |

The workflow cannot run before it is on `test`. The first merge is the real test; the draft
step (criterion 5) keeps a broken run from publishing anything.

## 6. Observability (ODD)

- The workflow run is the log: each job prints the environment, version, tag and the size of
  every uploaded file. The publish job writes a step summary with the release link.
- Runtime errors of the apps go to Sentry when `FLEET_SENTRY_DSN` is set, with the
  environment `qa-app` or `prod-app` so they are told apart from the web app.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, download the artifacts of the run, install them on
  Windows (SmartScreen: *More info → Run anyway*, the installer is not signed) and on Android,
  and run criteria 2 to 4.
- **Promotion to production:** in the weekly `test` → `main` PR. It needs `VERSION` bumped
  (the tag `fleet-v<VERSION>` must not exist) and the keystore secrets in environment `prod`.
  PROD is not deployed yet, so the smoke check keeps the PROD release as a draft until it is.
- **Configuration per environment:** the secrets and variables of section 3, and the Firebase
  project of `docs/devops/tauri.md`.
- **Rollback:** delete or unpublish the release (`gh release delete <tag>`), or re-run an older
  workflow run. Server-side nothing changes.

## 8. Risks and open points

- Losing the Android keystore breaks in-place updates. The owner keeps a copy outside the repo.
- Windows installers are not code signed; SmartScreen warns. Accepted for the course.
- Without `Cargo.lock` the inner crates can move between runs. Accepted until a Rust
  toolchain is available locally to generate and commit it.
- A self-registered user has no role yet (out of scope, see section 2).

## 9. Links

- Jira: FTW-91
- ADR-023, `docs/devops/tauri.md`, FTW-89
- Pull request: <link when opened>
