# FTW-25 · react-tauri – TanStack Query, Zustand, React Hook Form and Tauri

Checklist items: *Hello world in Tauri*, *one query with TanStack Query*, *one store with
Zustand* and *one validated form with React Hook Form*. Same versions as `apps/fleet`
(React 18.3, Vite 6, TypeScript 5).

## 1. In the browser

```bash
cd spikes/ftw-25/react-tauri
pnpm install --ignore-workspace
pnpm dev                       # http://localhost:5173
```

Check: the list shows *Loading…* then the vehicles (TanStack Query); the speed of PBA-1234
changes every second and clicking a vehicle selects it (Zustand); an empty field or a plate
not in the format `ABC-1234` shows a message, PBA-1234 shows the error of the fake API, and a
new plate refreshes the list by itself (React Hook Form + mutation + `invalidateQueries`).

## 2. As a desktop app with Tauri 2 (Windows)

Prerequisites: Rust (stable, via rustup), Microsoft C++ Build Tools and WebView2
(https://v2.tauri.app/start/prerequisites/).

```bash
pnpm tauri init --ci -A fleetpulse-spike -W "FleetPulse spike" -D ../dist -P http://localhost:5173 --before-dev-command "pnpm dev" --before-build-command "pnpm build"
pnpm tauri dev                 # opens the same React page in a desktop window
pnpm tauri build               # installer in src-tauri/target/release/bundle/
```

`tauri init` creates `src-tauri/` (Rust project, `tauri.conf.json` and icons). Commit
`src-tauri/` but not `src-tauri/target/`.

### Troubleshooting on Windows

- `linker link.exe not found`: install Build Tools for Visual Studio 2022 with *Desktop development
  with C++* (MSVC v143 and the Windows SDK), restart, then `rustup default stable-msvc`.
- `EBUSY ... src-tauri\target\...dll`: Vite must not watch `src-tauri` (already set in `vite.config.ts`).
- The first `pnpm tauri dev` compiles about 350 Rust crates and takes several minutes.

## 3. Android (optional)

Needs Android Studio with the SDK and NDK: `pnpm tauri android init` then `pnpm tauri android dev`.
Applies later to `apps/fleet` (FTW-46) and `apps/fleet/src-tauri` (FTW-89).
