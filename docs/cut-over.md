# Cut-over plan: `refactor` into `dev`

Sprint-Refactor rebuilt the monorepo on the `refactor` branch (epic
[FTW-137](https://brunosapedro123.atlassian.net/browse/FTW-137)). The cut-over is PR #136,
`refactor` into `dev`. After it, `dev` is the integration branch again and `refactor` is no longer
used.

## 1. State

- `dev` has no commit that `refactor` lacks (`git rev-list --count origin/refactor..origin/dev`
  is `0`), so PR #136 only adds work and loses nothing.
- Everything that lived on `dev` is migrated: the four backend services, `web`, `customer`,
  `landing`, `cms`, Tauri, the OpenAPI contract, `infra/` (compose, Keycloak, Terraform), the
  Playwright, Postman and simulator tests, and the deploy workflows. The two placeholders
  without code (`frontend/apps/wasm`, `tests/load`) are now `docs/wasm.md` and
  `docs/load-testing.md`.
- The rules of `dev`, `test` and `main` require four checks; the workflows produce all of them
  again (FTW-163), so the rules do not change.

| Required check | Produced by |
| --- | --- |
| `Frontend (pnpm / turbo)` | `ci.yml`: every workspace except the Gradle backend |
| `Backend (Gradle)` | `ci.yml`: the Gradle backend |
| `Commit messages` | `commitlint.yml` |
| `Quality analysis` | `ci.yml`: SonarCloud and its quality gate (`sonar-project.properties`) |

## 2. Steps

1. Merge the open PRs into `refactor` (each one with its approval and green checks), FTW-163
   first, so PR #136 reports the four required checks. Nobody bypasses the rules.
2. If the quality gate fails on PR #136, fix what SonarCloud reports in a PR into `refactor`.
3. Re-run the checks of PR #136 and re-approve it on the final code; then merge it with a merge
   commit (no squash), so every Jira key stays in the history.
4. New branches start from `dev`; `refactor` is kept read-only for reference.
5. Run the smoke test (section 4) on a clean clone and record the result here.

## 3. Debt left on purpose

Every `shortcut:` marker names its limit and what lifts it:

| File | Limit | Lifted by |
| --- | --- | --- |
| `.github/workflows/release-apps.yml` | QA patch number is the run number | bump MINOR in `VERSION` after 999 runs |
| `apps/backend/build-logic/.../fleetpulse.java-conventions.gradle.kts` | fixed version | read `VERSION` again with the release workflows |
| `apps/backend/services/core-api/build.gradle.kts` | Mongo has only the health check | route history (Sprint 4) |
| `apps/backend/services/gps-gateway/.../LogPositionPublisher.java` | positions are only logged | FTW-59 |
| `apps/web/vite.config.ts` | dev-only proxy | web and API on different origins: CORS or ALB routing |

## 4. Smoke test

On a clean clone, follow [Run locally](../README.md#run-locally) and check:

| # | Step | Result |
| --- | --- | --- |
| 1 | `docker compose -f infra/compose.yaml up -d --build` | |
| 2 | sign in at http://localhost:5173/app/ | |
| 3 | the vehicle list shows DEMO-001 to DEMO-003 | |
| 4 | the GPS simulator moves a vehicle on the live map | |

Not run yet: it is done after step 3 of section 2.
