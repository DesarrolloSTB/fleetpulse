# FTW-32: Turn the repository into a Turborepo + Gradle multi-project monorepo

Complete example of the SDD template (`specs/_template.md`), required by FTW-36. The spec is
written after the task, from the merged code, so it also records what is still open.

| Field | Value |
| --- | --- |
| Jira | [FTW-32](https://brunosapedro123.atlassian.net/browse/FTW-32) |
| Owner | Bruno Sampedro (DevOps/SRE) |
| Sprint | Sprint 1 |
| Spec status | Implemented |
| Course requirement | #1 Monorepo (Confluence 1.3 Scope and technology checklist) |
| Product requirement | None (platform task); supports NFR-06 (reviewed PRs and automated build) |
| Branch | `init/boilerplate` (merged into `dev` with PR #2) |

## 1. Context

The prototype had separate folders for the backend, the frontend and the Android app, built
with different tools. Course requirement #1 asks for one repository, and the plan needs one
place for the backend services, the three frontends, shared packages, infrastructure and docs
(Confluence 6.1 Containers, CI/CD and PR workflow; ADR-014 Microfrontends; ADR-002 Backend
framework).

## 2. Requirement

- **Course requirement:** #1 Monorepo: everything lives in
  [github.com/sampedro2002/fleetpulse](https://github.com/sampedro2002/fleetpulse).
- **Product requirement:** none.
- **In scope:** folder layout, pnpm workspaces with Turborepo for JavaScript/TypeScript, Gradle
  multi-project for Java, pinned tool versions, README with the new structure.
- **Out of scope:** CI/CD pipelines (FTW-42), Docker images (FTW-47), real application code
  (Sprint 2 and later tasks).

## 3. Contract

Infrastructure and tooling contract (what every other task can rely on):

| Area | Contract |
| --- | --- |
| Folders | `backend/core-api`, `backend/gps-gateway`, `backend/api-gateway`, `backend/assistant`, `apps/fleet`, `apps/customer`, `apps/landing`, `apps/wasm`, `packages/ui`, `packages/contracts`, `automation/n8n`, `infra`, `tests/e2e`, `tests/load`, `docs`, `specs` (Confluence 6.1) |
| JavaScript workspaces | `pnpm-workspace.yaml` includes `apps/*` and `packages/*`; pnpm 12.23.0 is the only package manager (`packageManager` in `package.json`); Node 24 LTS (`.node-version`) |
| Turborepo tasks | `turbo.json` defines `build` (outputs `dist/**`, `.astro/**`), `test` and `lint`; root scripts `pnpm build`, `pnpm test`, `pnpm lint` run them |
| Java projects | `settings.gradle.kts` includes the four `backend/*` projects; `build.gradle.kts` sets Java 21 and the Spring Boot 4.1.3 BOM; Gradle 8.14.8 through the wrapper (`./gradlew`) |
| Local infrastructure | `infra/compose.yaml` with pinned images: PostgreSQL 16 + pgvector 0.8.7, MongoDB 8.0.38, Redis 7.4.12, Keycloak 26.0.8 |
| Environment | `.env.example` with placeholders only; `.env` is ignored by Git |

## 4. Acceptance criteria

The four criteria of the Jira task, written as Given / When / Then.

| # | Given | When | Then | Status |
| --- | --- | --- | --- | --- |
| 1 | A fresh clone with Node 24, pnpm and JDK 21 | The developer runs the build | The frontend apps and packages build with `pnpm turbo run build` and the backend with `./gradlew build` | Met in CI: since PR #11 (FTW-42, merged 2026-11-30) `ci.yml` runs `pnpm turbo run lint test build` and `./gradlew build` as two parallel jobs on every PR. Locally the root `pnpm build` still runs Turborepo only, so a single local command stays open (section 8) |
| 2 | A CI run of the build | Turborepo runs `build`, `test` or `lint` | Unchanged workspaces are taken from the Turbo cache | Met: since PR #11 (FTW-42) the `Frontend (pnpm / turbo)` job of `.github/workflows/ci.yml` restores `.turbo/cache` with `actions/cache`, keyed on `pnpm-lock.yaml`, `turbo.json` and every `package.json`. The local cache also works (`.turbo/` is ignored by Git) |
| 3 | A new team member | Opens the README | The structure table matches the real folders | Met: README in `dev` (PR #4, FTW-31) |
| 4 | The task is reviewed | The reviewer looks for its spec | `specs/FTW-32.md` exists and is linked | Met by this file (FTW-36) |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Build | Every JavaScript workspace builds | `pnpm turbo run build` | Local and CI on every PR (`ci.yml`, FTW-42) |
| Lint | TypeScript checks of every workspace | `pnpm turbo run lint` | Local and CI on every PR (`ci.yml`, FTW-42) |
| Unit (backend) | The Spring Boot context of each service starts | `./gradlew check` (JUnit 5, one `*ApplicationTests` per service) | Local and CI on every PR (`./gradlew build` in `ci.yml`, FTW-42) |
| Manual | A fresh clone follows the README and builds without help | README steps | Developer laptop (Windows and Linux) |

No product test cases of 8.1 apply: the task has no user-facing behaviour.

## 6. Observability (ODD)

Not applicable: the task adds no runtime code. The build logs of the CI pipeline (`ci.yml`,
FTW-42) are the evidence.

## 7. QA and production impact

- **Validation in QA:** after the merge to `test`, the pipeline builds every workspace and every
  backend project from a clean checkout; the build must be green and use the pinned versions.
- **Promotion to production:** with the weekly `test` → `main` PR approved by Thursday 18:00
  (Confluence 6.1), once the QA build is green. Nothing is deployed: the change is the shape of
  the repository.
- **Configuration per environment:** none. Each environment copies `.env.example` and fills its
  own values (Confluence 6.2); no secrets are in the repository.
- **Rollback:** revert the merge commit of the PR in `dev`.

## 8. Risks and open points

- **Evidence of criteria 1 and 2 (updated 2026-12-01, `dev` at `f1f4bf2`):** the CI part is
  closed. PR #11 (FTW-42) added `.github/workflows/ci.yml`, which builds the frontend with
  Turborepo (with the `.turbo/cache` cache) and the backend with Gradle on every PR. The first
  check, on 2026-11-30 at commit `7e55696`, was made before that merge.
- **One local build command (still open):** the root `pnpm build` does not call Gradle, so a
  developer still runs two commands. Options: a Turborepo task that calls `./gradlew build`, or
  a root script that runs both. Owner: Bruno (FTW-32) or a follow-up task.
- **Jira text and final folders:** the Jira task proposed `apps/backend`, `apps/web` and
  `apps/gateway`; the merged layout uses `backend/*` and `apps/fleet`, as in Confluence 6.1.
  This spec follows the merged layout.

## 9. Links

- Jira: [FTW-32](https://brunosapedro123.atlassian.net/browse/FTW-32); follow-ups FTW-33, FTW-42, FTW-47
- CI evidence: PR #11 (`feature/FTW-42-ci-cd` → `dev`), `.github/workflows/ci.yml`,
  `docs/devops/ci-cd.md`
- Confluence: 1.3 Scope and technology checklist, 6.1 Containers, CI/CD and PR workflow, 9. Decisions
- Commits: `11d095a` scaffold, `5bb8d08` and `758b44d` Gradle 8.14.8 and Spring Boot 4.1.3,
  `79656db` Node 24 and pnpm only, `823a3ad` pinned image tags
- Pull request: #2 (`init/boilerplate` → `dev`); README extended in #4 (FTW-31)
