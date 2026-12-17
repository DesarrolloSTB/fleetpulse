# 11.3 Spike: Astro, Tauri, TanStack Query, Zustand and React Hook Form

Jira: FTW-25 · Owner: Daniel Tumbaco (Frontend) · Branch: `feature/FTW-25-frontend-spike`.
All artefacts are under `spikes/ftw-25/`. Full notes and references: Confluence
*FleetPulseWeb > 11. Training > 11.3*.

## Versions (same as the repository)

| Tool | Version | Source |
| --- | --- | --- |
| Node.js | 24 LTS | `.node-version` |
| pnpm | 12.23.0 | `package.json` (`packageManager`) |
| React / React DOM | ^18.3.1 | `apps/fleet` |
| Vite / @vitejs/plugin-react | ^6.0.0 / ^4.3.4 | `apps/fleet` |
| TypeScript | ^5.7.2 | `apps/*` |
| Astro | ^5.1.0 | `apps/landing` |
| @tanstack/react-query | ^5 | new, works with React 18 |
| zustand | ^5 | new, needs React 18+ |
| react-hook-form | ^7 | new |
| @tauri-apps/cli | ^2 | new (Tauri 2, ADR-023) |

The spike folders are **not** pnpm workspaces (`apps/*`, `packages/*`): install them with
`pnpm install --ignore-workspace` inside each folder.

## Installed versions (pnpm-lock.yaml and Cargo.lock, 2026-11-29)

React 18.3.1 · Vite 6.4.6 · @vitejs/plugin-react 4.7.0 · TypeScript 5.9.3 · Astro 5.18.2 ·
@tanstack/react-query 5.108.4 · zustand 5.1.0 · react-hook-form 7.92.0 · @tauri-apps/cli 2.13.0 ·
tauri (Rust crate) 2.13.0. They match the versions of `apps/fleet` and `apps/landing`.

## Exercises

| Folder | What it shows | FTW-25 checklist |
| --- | --- | --- |
| `astro-cms/` | Astro page whose texts come from a headless CMS (Strapi) at build time | Hello world in Astro reading one text from a headless CMS |
| `react-tauri/` | Vehicle list, live speed and Add vehicle form, in the browser and in a Tauri window | Hello world in Tauri · TanStack Query · Zustand · React Hook Form |

## Jamstack in short

Pages are built ahead of time (SSG) and served as static files from a CDN; the dynamic parts
come from APIs. Astro reads the landing texts from the headless CMS during the build, so editors
change content without touching code and a new build publishes it.

## What we learned

- **Astro + CMS:** an Astro 5 content collection can use an async function as its loader, so one
  `fetch` to the CMS API is enough. Only the loader changes between Strapi and Contentful.
- **Tauri 2:** the same Vite build (`dist/`) becomes a desktop installer (`tauri build`) and an
  Android app (`tauri android build`).
- **Background location on Android:** the official geolocation plugin tracks the position while
  the app is open; tracking with the app closed needs an Android foreground service with a fixed
  notification (community plugin or a small Kotlin plugin). To prove on a real phone (FTW-89).
- **State:** TanStack Query owns server data, Zustand owns live messages and UI state, React Hook
  Form owns one form until it is sent (as a TanStack Query mutation). Server data is not copied
  into Zustand.
- **Routing:** React Router, not Next.js (confirms ADR-001).

## Problems found on Windows and how they were solved

| Problem | Cause | Solution |
| --- | --- | --- |
| `linker link.exe not found` when running `pnpm tauri dev` | Rust on Windows needs the Microsoft linker and the Windows SDK | Install Build Tools for Visual Studio 2022 with the workload *Desktop development with C++*, restart, and use `rustup default stable-msvc` |
| `EBUSY: resource busy or locked` on a `.dll` in `src-tauri/target` | Vite watched `src-tauri`, where Rust locks files while it compiles | `server.watch.ignored: ['**/src-tauri/**']` in `vite.config.ts` |
| Warning `Tauri dir not empty` | `tauri init` was run twice | Not an error; do not use `--force` |

## Verification

| Check | Result |
| --- | --- |
| `astro-cms`: `pnpm dev` and `pnpm build` | OK on 2026-11-29 (Astro 5.18.2): the page shows the two texts and `dist/index.html` is static HTML ("Text source: local JSON copy") |
| `astro-cms` reads Strapi with `STRAPI_URL` | Not run (optional): no Strapi instance yet; the CMS choice is ADR-006 |
| `react-tauri`: `pnpm dev` | OK on 2026-11-29 (Windows, Vite 6.4.6): list, live speed and form work in the browser |
| `react-tauri`: `pnpm tauri dev` opens the desktop window | OK on 2026-11-29 (Windows, Tauri 2). Needed: Build Tools for Visual Studio 2022 with C++ (MSVC linker) and `server.watch.ignored: ['**/src-tauri/**']` in `vite.config.ts` (EBUSY error on Windows) |
| Bruno told about background location (FTW-26) | _to fill_ |
| 15-minute session with the team | _to fill: date_ |
