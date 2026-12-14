# ADR-031: Repository layout of the refactor (apps, packages, infra, docs)

- **Status:** Accepted
- **Date:** 2026-12-13
- **Jira:** FTW-137, FTW-166
- **Supersedes:** ADR-030

## Context
ADR-030 proposed `frontend/`, `backend/`, `contracts/` and `tests/` at the root. While the
refactor (epic FTW-137) rebuilt the monorepo, the team chose the default Turborepo layout instead,
so one tool runs every workspace, the Gradle backend included. This ADR records the layout the
code has and where new code goes.

## Options
1. ADR-030: split the root by side (`frontend/`, `backend/`, `contracts/`, `tests/`).
2. Turborepo layout: every app in `apps/*`, every shared library in `packages/*`, both pnpm
   workspaces; the Gradle backend is one more workspace in `apps/backend`.

## Decision
Option 2.

```text
apps/       backend (Gradle: services/*, libs/*, build-logic), web, customer, landing, cms, e2e
packages/   api-contract (OpenAPI), ui, eslint-config, typescript-config
infra/      compose files, Caddyfile, db/, keycloak/, terraform/
docs/       adr/, specs/, devops/, security/
```

Why:
- **One command for everything:** `pnpm turbo run build lint check-types test` builds and tests
  the TypeScript apps and the Java services. `apps/backend/package.json` maps the tasks to
  Gradle through `gradle.mjs`, so `--affected`, `--filter` and the Turborepo cache work for the
  backend too.
- **Two workspace globs, no exceptions:** `pnpm-workspace.yaml` lists only `apps/*` and
  `packages/*`; a new folder there is a workspace without editing any config.
- **One contract for both sides:** `packages/api-contract` is a workspace package. Its build
  produces the TypeScript types the apps import, and core-api generates its Java interfaces from
  the same `openapi.yaml` (FTW-158), so a contract change rebuilds both.
- **System tests are an app:** `apps/e2e` (Playwright, Postman, GPS simulator) has its own
  dependencies and runs like any other workspace.

### Where new code goes

| New code | Folder | What picks it up |
| --- | --- | --- |
| Web, desktop or mobile app | `apps/<app>` with a `package.json` | pnpm workspace glob; `deploy.yml` publishes `apps/<app>/Dockerfile` as `<app>-app` (`web` is `fleet-app`) |
| Shared TypeScript library | `packages/<pkg>` | pnpm workspace glob |
| Java service | `apps/backend/services/<svc>` with a `build.gradle.kts` | `settings.gradle.kts` includes it; `deploy.yml` builds it with `apps/backend/Dockerfile` and `SERVICE=<svc>` |
| Shared Java library | `apps/backend/libs/<lib>` with a `build.gradle.kts` | `settings.gradle.kts`; services add `implementation(project(":libs:<lib>"))` |
| API change | `packages/api-contract` (`paths/`, `components.yaml`) | the TypeScript build and the core-api generator |
| Infrastructure | `infra/` | compose files and Terraform |

## Consequences
- **Good:** One build tool and one cache for the whole repository; a new app, library or service
  needs no workspace or settings change; the contract cannot drift between Java and TypeScript.
- **Bad:** The root does not separate frontend from backend, so `apps/` mixes deployable apps
  with the test app `apps/e2e`; Gradle commands run from `apps/backend`, not from the root.
