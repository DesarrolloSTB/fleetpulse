# ADR-030: Repository layout (frontend, backend, contracts, infra, tests, docs)

- **Status:** Superseded by [ADR-031](ADR-031-repository-layout-refactor.md): the refactor (FTW-137) kept the Turborepo `apps/` and `packages/` layout instead
- **Date:** 2026-12-04
- **Jira:** FTW-129

## Context

The repository grew with the default Turborepo and Gradle folder names (`apps/`, `packages/`, `backend/<service>/`) plus several root folders (`specs/`, `spikes/`, `automation/`). The team wants a layout where the top level immediately communicates which side of the system a file belongs to (`frontend/` or `backend/`) and where cross-cutting folders are few and obvious:

- **Inside `frontend/` or `backend/`:** everything that belongs to one side only, including its unit tests.
- **At the root:** everything that crosses both sides (`contracts/`, `infra/`, `tests/`, `docs/`).

Depends on `ADR-014` (independent frontends), `ADR-016` (hexagonal services), `ADR-024` (monorepo), `ADR-027` (microfrontends) and `ADR-028` (gRPC GPS ingestion).

## Options

1. Keep the default Turborepo/Gradle root layout (`apps/`, `packages/`, `backend/<service>/`, `specs/`, `spikes/`, `automation/`).
2. Reorganize the root into `frontend/`, `backend/`, `contracts/`, `infra/`, `tests/`, and `docs/`, keeping older ADRs and closed specs as historical records and documenting the path mapping here.

## Decision

Option 2 (Proposed): reorganize the repository into `frontend/`, `backend/`, `contracts/`, `infra/`, `tests/`, and `docs/`.

### Target layout

```text
fleetpulse/
├── frontend/                       # Everything JS/TS (pnpm + Turborepo)
│   ├── apps/
│   │   ├── fleet/                  #   React + Vite + Tauri
│   │   ├── customer/               #   React + Vite
│   │   ├── landing/                #   Astro
│   │   └── wasm/                   #   placeholder
│   └── packages/
│       └── ui/                     #   @fleetpulse/ui
│
├── backend/                        # Everything Java (Gradle)
│   ├── services/                   #   deployable: one Dockerfile each
│   │   ├── api-gateway/
│   │   ├── core-api/
│   │   ├── gps-gateway/
│   │   └── assistant/
│   └── libs/                       #   shared code, never deployed (created on first use)
│
├── contracts/                      # Shared by frontend and backend
│   └── openapi/                    #   openapi.yaml, components.yaml, paths/
│       (proto/ and events/ are added by the tasks that need them)
│
├── infra/
│   ├── .env.example, Caddyfile, compose*.yaml, db/, keycloak/, terraform/
│   └── automation/n8n/             #   moved from automation/
│
├── tests/                          # System tests across frontend and backend
│   ├── e2e/                        #   Playwright
│   ├── load/                       #   k6
│   └── postman/
│
├── docs/
│   ├── adr/                        #   + ADR-030-repository-layout.md
│   ├── specs/                      #   moved from specs/
│   ├── spikes/                     #   moved from spikes/ (archived learning exercises)
│   ├── devops/, security/
│   └── definition-of-done.md
│
├── .github/, gradle/
├── .gitattributes, .gitignore, .dockerignore, .node-version, commitlint.config.js
├── package.json, pnpm-workspace.yaml, pnpm-lock.yaml, turbo.json
├── settings.gradle.kts, build.gradle.kts, gradlew, gradlew.bat
└── README.md, VERSION
```

### Old to new paths

| Old | New |
| --- | --- |
| `apps/<app>` | `frontend/apps/<app>` |
| `packages/ui` | `packages/ui` |
| `packages/contracts/*` | `packages/api-contract/*` |
| `backend/<service>` | `backend/services/<service>` |
| Gradle project `:backend:<service>` | `:backend:services:<service>` |
| `automation/n8n` | `infra/automation/n8n` |
| `.env.example` | `infra/.env.example` |
| `specs/`, `sprint1/` | `docs/specs/` |
| `spikes/` | `docs/spikes/` |

### Where new things go

| To add | Put it in | Anything else to touch |
| --- | --- | --- |
| Web, desktop or mobile app | `frontend/apps/<app>` | Nothing (workspace glob) |
| Shared TS library | `frontend/packages/<pkg>` | Nothing |
| Java service | `backend/services/<svc>` with a `Dockerfile` | Nothing (Gradle and deploy discover it) |
| Shared Java library | `backend/libs/<lib>` without a `Dockerfile` | `implementation(project(":backend:libs:<lib>"))` in its users |
| REST endpoint, gRPC message or event | `contracts/` first | Update manual types/controllers for now (codegen is planned for a follow-up task) |
| Service in another language | New ADR first | Its own build file inside `backend/services/<svc>` |

### Root files

Only repository-wide tooling and entry-point files stay at the root:

| File | Why it stays at the root |
| --- | --- |
| `.github/` | GitHub only reads workflows, templates, and `CODEOWNERS` at the root. |
| `.gitignore`, `.gitattributes`, `README.md` | Repository-wide Git configuration and the landing page of the repo. |
| `package.json`, `pnpm-workspace.yaml`, `pnpm-lock.yaml`, `turbo.json` | Turborepo requires `turbo.json` next to the workspace root `package.json`; repo-wide tools such as `commitlint` are also installed here. |
| `.node-version` | Read by `setup-node` in CI and Node version managers (`fnm`, `nvm`) walking up from the working directory; applies to the whole repo, including `commitlint`. |
| `commitlint.config.js` | Validates commit messages for the entire repo and uses JavaScript functions, so it cannot live as JSON inside `package.json`. |
| `VERSION` | Product version read by Gradle, `deploy.yml`, and future frontend release steps. |
| `settings.gradle.kts`, `build.gradle.kts`, `gradlew`, `gradlew.bat`, `gradle/`, `.dockerignore` | Keeping both build-tool entry points (`pnpm`/`turbo` and Gradle) at the root is standard for multi-language monorepos so every build runs from one place. |

Moving Gradle into `backend/` was explicitly rejected: it would change every Gradle project path again (`:backend:services:core-api` → `:services:core-api`), shrink the Docker build context to `backend/` (breaking `COPY VERSION` across the four Dockerfiles and `deploy.yml`), and force CI, SonarCloud, and IDE configurations to run from a subdirectory.

`.env.example` was moved to `infra/.env.example` because Docker Compose looks for `.env` in the directory of the compose file (`infra/`), not at the repository root.

## Consequences

- **Good:** Clear top-level separation between frontend, backend, shared contracts, infrastructure, system tests, and documentation; Gradle and deploy auto-discover services under `backend/services/`.
- **Bad:** Gradle project paths (`:backend:services:*`) and workspace paths change once, requiring team members to run `pnpm install`, re-import Gradle in their IDE, and rebase open branches; SonarCloud module keys for backend services change unless overridden.
