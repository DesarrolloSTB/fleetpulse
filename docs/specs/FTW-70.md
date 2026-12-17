# FTW-70: Frontend unit tests with Vitest and Testing Library, and E2E tests with Playwright

| Field | Value |
| --- | --- |
| Jira | [FTW-70](https://brunosapedro123.atlassian.net/browse/FTW-70) |
| Owner | Daniel Tumbaco (Frontend) |
| Sprint | Sprint 3 – Live Fleet Tracking |
| Spec status | Implemented |
| Course requirement | #8 Testing (unit, E2E) |
| Product requirement | none (quality of the login and vehicle list of FTW-46 and the live map of FTW-61) |
| Branch | `feature/FTW-70-frontend-tests` |

## 1. Context

The `Frontend (pnpm / turbo)` job of `ci.yml` already runs `vitest --coverage` (FTW-131), but
there was no minimum. `apps/fleet` had 57 % line coverage: `App`, `LoginView`, `useSession`,
`useVehicleList` and `loadConfig` had no tests. `apps/landing` had 79.9 % and `packages/ui`
94 %. There were no E2E tests (`apps/e2e/` had a README only).

## 2. Requirement

- **In scope:** unit tests for the fleet view models (hooks), services and components, a CI
  gate of 80 % line coverage in `apps/fleet`, `apps/landing` and `packages/ui`, and three
  Playwright flows (login, vehicle list, live map) that run in CI with the report as an artifact.
- **Out of scope:** running the E2E flows against QA after the deploy (`e2e-qa` job). It needs a
  reachable QA and a test user; it is added with FTW-100. `apps/customer` is still a placeholder
  (Sprint 4) and has no gate.

## 3. Contract

- **Tooling:** `thresholds: { lines: 80 }` in the Vitest coverage config of the three packages.
  `pnpm turbo run test -- --coverage` (the CI step) fails when a package drops under 80 %.
  `pnpm test` without `--coverage` does not check it.
- **New tests in `apps/fleet`:** `App.test.tsx` (loading, login with error, signed in with
  logout; the live feed hook is mocked), `useSession.test.ts`, `useVehicleList.test.tsx` (no token, ready, empty, 401 without
  retry, error with retry) and `loadConfig` cases in `runtimeConfig.test.ts`.
- **E2E (`apps/fleet/e2e/fleet.e2e.ts`, `playwright.config.ts`):** Chromium against the Vite
  dev server. Keycloak (discovery, login redirect, token), `GET /api/v1/vehicles`, the STOMP
  socket `/ws` and the map tiles are mocked with `page.route` and `page.routeWebSocket`, so no
  backend is needed. `pnpm --filter @fleetpulse/fleet e2e` runs them; CI runs them in the
  `Frontend (pnpm / turbo)` job and uploads `playwright-report`.
- **New test in `apps/landing`:** a `getCms` case in `cms.test.ts`.
  `src/lib/types.ts` is left out of the coverage: it only has TypeScript types, and on Windows
  Vitest counted its 124 lines as not covered.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | A PR that changes the frontend | CI runs the tests with coverage | fleet, landing and ui have ≥ 80 % lines |
| 2 | A change that drops a package under 80 % | CI runs | the `Frontend (pnpm / turbo)` job fails |
| 3 | A 401 from the API | `useVehicleList` loads | the state is `unauthorized` and the call is not retried |
| 4 | The login page | the user signs in with Keycloak | the app shows the user name |
| 5 | A signed-in user | the API returns a vehicle | the list shows its plate, model and status |
| 6 | The live map is open | a STOMP position arrives | the map shows the vehicle and the list shows the new speed |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | fleet hooks, services and views; landing CMS client | Vitest and Testing Library | CI on every PR |
| End to end | login, vehicle list, live map | Playwright (mocked backend) | CI on every PR |

## 6. Observability (ODD)

Not applicable (tests and CI config only).

## 7. QA and production impact

No runtime change. Nothing changes in QA or PROD. Rollback: revert the PR.

## 8. Risks and open points

- The E2E flows use a mocked backend. Running them against QA (`e2e-qa`) is open for FTW-100.

## 9. Links

- Jira: FTW-70, FTW-61, FTW-100, FTW-131
- Pull request: <link when opened>
