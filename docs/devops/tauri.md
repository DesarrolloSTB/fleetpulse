# Desktop and Android app with Tauri (FTW-89)

`apps/web` (login and vehicle list, FTW-46) is packaged with Tauri 2 for Windows and
Android (ADR-023). Spec: [`docs/specs/FTW-89.md`](../specs/FTW-89.md).

There are two variants. Both use the Keycloak public client `fleetpulse-app`.

| Variant | App name | Build variables | Desktop | Android |
| --- | --- | --- | --- | --- |
| QA | FleetPulse Fleet QA | `apps/web/.env.qa.local` | `pnpm desktop:qa` | `pnpm android:qa` |
| PROD | FleetPulse Fleet | `apps/web/.env.prod.local` | `pnpm desktop:prod` | `pnpm android:prod` |

QA uses identifier `com.fleetpulse.fleet.qa` and PROD uses `com.fleetpulse.fleet` (with separate Windows WiX upgrade codes), so both variants can be installed side by side.

## 1. Prerequisites (Windows)

1. Node 24 and pnpm (`corepack enable`), as for the web app.
2. Rust stable with the MSVC toolchain: install from https://rustup.rs, then
   `rustup default stable-msvc`.
3. Build Tools for Visual Studio 2022 with *Desktop development with C++* (MSVC and the
   Windows SDK). WebView2 is already part of Windows 10 and 11.
4. Android only:
   - Android Studio with the SDK Platform, *SDK Command-line Tools*, *NDK (Side by side)* and
     *Android SDK Platform-Tools*.
   - The JDK of Android Studio.
   - Environment variables (PowerShell, then open a new terminal):

     ```powershell
     [System.Environment]::SetEnvironmentVariable("JAVA_HOME", "C:\Program Files\Android\Android Studio\jbr", "User")
     [System.Environment]::SetEnvironmentVariable("ANDROID_HOME", "$env:LocalAppData\Android\Sdk", "User")
     [System.Environment]::SetEnvironmentVariable("NDK_HOME", "$env:LocalAppData\Android\Sdk\ndk\<version>", "User")
     ```

   - Rust targets:
     `rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android x86_64-linux-android`

Full list: https://v2.tauri.app/start/prerequisites/

## 1.1 Rust lock file (`Cargo.lock`)

`apps/web/src-tauri/Cargo.lock` is **not** committed in FTW-89 (it is in
`src-tauri/.gitignore`) to keep the PR small. `cargo` makes it on the first build.
`Cargo.toml` pins `tauri = "=2.13.0"` and `tauri-build = "=2.8.0"`; the inner crates can get
newer compatible versions. The exact versions of the FTW-89 test are listed in
[`apps/web/README.md`](../../apps/web/README.md) (section 4). `Cargo.lock` will be
committed again with the pipeline of FTW-91.

## 2. Build variables

```powershell
cd apps/web
Copy-Item .env.qa.example .env.qa.local
Copy-Item .env.prod.example .env.prod.local
```

Replace `fleetpulse.example.com` with the real domain. The `*.local` files are ignored by Git.

`VITE_WS_BASE_URL` is the address of the live channel. It stays on the web host when the API moves to
the API Gateway, and the customer links use its host too. Without it, the app uses the host of
`VITE_API_BASE_URL` (FTW-210).

## 3. Desktop

```powershell
pnpm install
pnpm --filter @fleetpulse/ui build
cd apps/web
pnpm desktop:dev      # window with hot reload against QA (http://localhost:1420)
pnpm desktop:qa       # installer of QA
pnpm desktop:prod     # installer of PROD
```

Opening the app again shows the window that is already open, with its last size and position
(FTW-225). To start with the default size, close the app and delete `.window-state.json` in
`%APPDATA%\com.fleetpulse.fleet.qa`. The desktop build needs Rust 1.94 or newer.

The installers are in `apps/web/src-tauri/target/release/bundle/msi/` and `.../nsis/`.
The first build compiles about 400 Rust crates and takes several minutes.

The `-setup.exe` shows these pages: welcome, terms (`src-tauri/TERMS.txt`), install location,
Start menu folder, progress, and finish (open the app, desktop shortcut). It installs for the
current user, so it does not ask for administrator rights. The `.msi` shows the same terms.
`TERMS.txt` is a copy of the CMS legal pages: change both together.

### Linux, macOS and iOS

A build only runs on its own system, so these installers come from the pipeline (section 5).

- **Linux:** install the `.deb` or `.rpm`, or run the `.AppImage` (`chmod +x` first). They are built
  on Ubuntu 22.04 and need its glibc (2.35) or newer. Linux packages show no terms page. The QA and
  PROD packages share the command `fleetpulse-fleet`, so install only one of them, or use the `.AppImage`.
- **macOS 11 or newer:** one `.dmg` for Intel and Apple Silicon. It shows the terms when it opens.
  The app has only an ad-hoc signature (no Apple Developer certificate), so macOS blocks it the first
  time: open it once, then **System Settings > Privacy & Security > Open Anyway**. Before macOS 15,
  right-click > **Open** also works.
- **iPhone and iPad (iOS 15 or newer):** the `.ipa` has no signature and iOS does not install it as it is.
  It must be signed first with an Apple account. TestFlight and the App Store need the paid Apple
  Developer Program. The pipeline does not sign it yet, and a failed iOS build does not stop the release.
  The phone cannot be used as GPS on iOS: the plugin of FTW-194 is only for Android.

## 4. Android

The Android project `apps/web/src-tauri/gen/android/` is **not** committed (it is in
`src-tauri/.gitignore`). Each developer generates it once, for their own Android SDK:

```powershell
cd apps/web
pnpm tauri android init
```

```powershell
cd apps/web
pnpm android:qa           # APK of QA
pnpm android:prod         # APK of PROD
```

For this sprint the scripts make a **debug** APK: it installs on any phone or emulator
without a signing key (`adb install -r <file>.apk`, or copy it to the phone). It is in
`apps/web/src-tauri/gen/android/app/build/outputs/apk/universal/debug/`.
A signed release APK (section 5) comes with the pipeline of FTW-91.

## 4.1 Switching between QA and PROD locally on Android

Run `pnpm tauri android init` again after switching between QA and PROD locally so the generated Android project in `src-tauri/gen/android/` matches the variant's application identifier.

## 5. Automated release pipeline and signing (FTW-91)

[`.github/workflows/release-apps.yml`](../../.github/workflows/release-apps.yml) builds the installers of Windows (`-setup.exe`, `.msi`), Linux (`.deb`, `.rpm`, `.AppImage`), macOS (universal `.dmg`) and iOS (unsigned `.ipa`) and a signed Android APK on pushes to `test` and `main`. **Only `main` creates a GitHub Release** (`fleet-v<VERSION>`). On `test` the files are workflow artifacts (`Windows-installers`, `Linux-installers`, `macOS-installers`, `iOS-installers` and `android-apk`, kept 14 days): open the run in **Actions** and download them.

Every release needs a new `VERSION`: `prepare` stops if `fleet-v<VERSION>` is already published.

1. `prepare` computes the target environment, version, and tag from `VERSION`. On `main` it also creates (or reuses on re-run) a **draft** GitHub Release.
2. `installers` (one run per system) and `android` build in parallel, patch `tauri.conf.json` (version and, on `main`, `tauri.prod.conf.json`), and upload the installers and signed APK as artifacts and, on `main`, to the draft release.
3. `publish` smoke-checks `<origin>/app/` and the Keycloak OIDC discovery endpoint, publishes the release on `main` (`--draft=false`), and on QA distributes the APK to Firebase App Distribution (`qa-testers`) if the Firebase secrets are configured.

### Secrets and variables

| Name | Kind | Scope | Used by |
| --- | --- | --- | --- |
| `ANDROID_KEYSTORE_BASE64` | secret | environment `qa` / `prod` | `android` |
| `ANDROID_KEYSTORE_PASSWORD` | secret | environment `qa` / `prod` | `android` |
| `ANDROID_KEY_ALIAS` | variable | environment `qa` / `prod` | `android` |
| `ANDROID_KEY_PASSWORD` | secret | environment `qa` / `prod` | `android` |
| `GOOGLE_SERVICES_JSON` | secret (JSON) | environment `qa` / `prod` | `android` (optional: without it an SOS does not ring with the app closed, FTW-120) |
| `FIREBASE_SERVICE_ACCOUNT` | secret (JSON) | environment `qa` | `publish` (optional) |
| `FIREBASE_ANDROID_APP_ID_QA` | variable | environment `qa` | `publish` (optional) |
| `FLEET_ORIGIN_QA`, `FLEET_ORIGIN_PROD`, `FLEET_SENTRY_DSN` | variable | repository | `prepare` / build (optional) |
| `FLEET_API_ORIGIN_QA`, `FLEET_API_ORIGIN_PROD` | variable | repository | origin of the API Gateway for Windows and Android (optional; empty = the web host, FTW-210) |

### Generating the Android keystore

The keystore and its passwords never go into the repository. Generate a PKCS12 keystore and encode it to base64 for `ANDROID_KEYSTORE_BASE64` (PowerShell):

```powershell
keytool -genkeypair -v -keystore $env:USERPROFILE\fleetpulse-qa.jks -storetype PKCS12 -keyalg RSA -keysize 2048 -validity 10000 -alias fleetpulse
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\fleetpulse-qa.jks")) | Set-Clipboard
```

Set `ANDROID_KEY_ALIAS` to `fleetpulse` and store the keystore and key passwords in `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEY_PASSWORD`. Keep a backup of the keystore outside the repo: losing it breaks in-place Android updates.

## 6. Firebase App Distribution (QA)

1. In the Firebase Console, create or select the project and add an Android app with package name `com.fleetpulse.fleet.qa`.
2. Copy its App ID (`1:...:android:...`) into the `qa` environment variable `FIREBASE_ANDROID_APP_ID_QA`.
3. Under **App Distribution → Testers & Groups**, create the group `qa-testers`.
4. In Google Cloud IAM, create a service account with the role **Firebase App Distribution Admin**, download its JSON key, and store the full JSON in the `qa` environment secret `FIREBASE_SERVICE_ACCOUNT`.

If either `FIREBASE_SERVICE_ACCOUNT` or `FIREBASE_ANDROID_APP_ID_QA` is unset, `publish` logs a notice and skips distribution without failing the release.

## 7. Server configuration (once per environment)

The app runs in a web view whose origin is `http://tauri.localhost` (Windows and Android) or
`tauri://localhost` (Linux, macOS and iOS). WebKit refuses a redirect from Keycloak to `tauri://`, so
on those systems the login also returns to `http://tauri.localhost/callback`, and
`src-tauri/src/lib.rs` opens it in the app. Both QA and PROD need:

1. `CORS_ALLOWED_ORIGINS` of core-api and the API gateway with these origins. They are already
   in `infra/compose.qa.yaml` and `infra/compose.prod.yaml`: pull the new compose file and run
   `docker compose -f infra/compose.<env>.yaml up -d core-api api-gateway`.
2. The client `fleetpulse-app` in Keycloak. `--import-realm` does not change a realm that
   already exists, so in the admin console of QA and PROD open
   **Clients → fleetpulse-app → Settings** and add:
   - **Valid redirect URIs:** `http://tauri.localhost/callback`, `tauri://localhost/callback`
   - **Valid post logout redirect URIs:** `http://tauri.localhost/*`, `tauri://localhost/*`
   - **Web origins:** `http://tauri.localhost`, `tauri://localhost`

   In QA also add `http://localhost:1420/*` to the post logout URIs, for `pnpm desktop:dev`.

## 8. Troubleshooting

- `Invalid parameter: redirect_uri` on the Keycloak page: step 7.2 is missing in that
  environment.
- The list shows an error and the dev tools show a CORS error: step 7.1 is missing.
- `linker link.exe not found`: install the C++ Build Tools (prerequisite 3), restart and run
  `rustup default stable-msvc`.
- `Cannot find module '@fleetpulse/ui'`: run `pnpm --filter @fleetpulse/ui build` first.
