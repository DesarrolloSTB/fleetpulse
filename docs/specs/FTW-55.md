# FTW-55: Backend unit and integration tests with JUnit 5 and Testcontainers

| Field | Value |
| --- | --- |
| Jira | [FTW-55](https://brunosapedro123.atlassian.net/browse/FTW-55) |
| Owner | Daniel Tumbaco (Backend) |
| Sprint | Sprint 3 – Live Fleet Tracking |
| Spec status | Implemented |
| Course requirement | #8 Testing and CI/CD |
| Product requirement | none (quality of the vehicle list API, FTW-43) |
| Branch | `feature/FTW-55-backend-testcontainers` |

## 1. Context

`core-api` (hexagonal since FTW-57) serves `GET /api/v1/vehicles`. Before this task its tests
used H2 in memory with simplified tables and a mocked `StringRedisTemplate`:

- H2 is not PostgreSQL. The H2 tables had no foreign keys, no `CHECK` constraints and
  `account_id` was an `INT`, while the real schema (`infra/db/postgres/schema.sql`) uses UUIDs.
  A query could pass in CI and fail in QA.
- `RedisLiveStateAdapter` (online window, optional fields, key names) had no test of its own.
- MongoDB and Redis health checks were turned off in the tests
  (`HealthIsPublicTests`: "FTW-55 adds them").
- JaCoCo reports were generated (FTW-131 sends them to SonarCloud) but no minimum was enforced.

Testcontainers starts real databases in Docker during the test and removes them at the end.
Confluence 8.1 QA test plan (ADR-021) lists it as the integration test tool.

## 2. Requirement

- **Course requirement:** #8 Testing and CI/CD: unit and integration tests run in the
  `Backend (Gradle)` CI job, and the job fails under the coverage threshold.
- **In scope (`core-api`):**
  - Unit tests of the use case and the controller, with no Spring and no database. The domain
    records have no logic of their own; they are covered through the use case tests.
  - Integration tests of the PostgreSQL and Redis adapters against real containers.
  - Functional test of `GET /api/v1/vehicles` with the whole application and real PostgreSQL,
    MongoDB and Redis.
  - JaCoCo rule: line coverage of `domain` and `application` ≥ 70 %, or the build fails.
  - CI uploads the HTML JaCoCo report as an artifact.
- **Out of scope:**
  - A MongoDB adapter test: `core-api` has no MongoDB adapter yet (position history arrives
    with FTW-59). MongoDB is checked through `/actuator/health` in the functional test. The
    container helper (`FleetPulseContainers.mongo()`) is ready for FTW-59.
  - `api-gateway`, `assistant` and `gps-gateway` (no domain code yet).
  - Making the CI job a required check on `dev`, `test` and `main`: that is a GitHub branch
    protection setting the repository owner changes (see section 8).

## 3. Contract

Infrastructure and tooling only. No production code changes.

| File | Change |
| --- | --- |
| `apps/backend/services/core-api/build.gradle.kts` | Testcontainers 2.x test dependencies (versions from the Spring Boot BOM); passes `infra/db/postgres/schema.sql` to the tests; `jacocoTestCoverageVerification` (≥ 70 % lines in `domain` and `application`) wired into `check` |
| `src/test/.../support/FleetPulseContainers.java` | PostgreSQL (`pgvector/pgvector:0.8.7-pg16` + real schema), MongoDB (`mongo:8.0.38`) and Redis (`redis:7.4.12-alpine`): the same images as `infra/compose.yaml` |
| `src/test/.../support/VehicleFixtures.java` | Two accounts, four profiles and four vehicles that satisfy every constraint of the real schema |
| `src/test/.../support/RedisFixtures.java` | Clears Redis and writes `vehicle:<id>:state` hashes like the GPS ingestion does |
| `src/test/.../adapters/out/persistence/JdbcVehicleCatalogAdapterPostgresTests.java` | 8 integration tests (PostgreSQL) |
| `src/test/.../adapters/out/redis/RedisLiveStateAdapterRedisTests.java` | 7 integration tests (Redis), the 30 s window as one parameterized test with 3 cases |
| `src/test/.../adapters/in/web/VehicleApiEndToEndTests.java` | 6 functional tests of the REST endpoint and health |
| `src/test/.../application/usecase/ListVisibleVehiclesUseCaseTest.java` | 5 unit tests (was 1) |
| `src/test/.../adapters/in/web/VehicleListControllerTest.java` | 3 unit tests |
| `.github/workflows/ci.yml` | New step "Upload JaCoCo coverage report" (artifact `jacoco-report`, also on failure) |

Commands:

```powershell
$env:JAVA_HOME = "<path to JDK 21>"
.\gradlew :backend:services:core-api:check :backend:services:core-api:jacocoTestReport
# report: apps/backend/services/core-api/build/reports/jacoco/test/html/index.html
```

The container tests use `@Testcontainers(disabledWithoutDocker = true)`: on a machine without
Docker they are **skipped**, not failed. The GitHub runner (`ubuntu-latest`) has Docker, so
they always run in CI. The existing H2 tests stay as the fast check.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The domain and use case code of `core-api` | `gradlew check` runs | Line coverage of `domain` + `application` is ≥ 70 % (today 100 %, 14/14 lines) |
| 2 | Coverage under 70 % | `jacocoTestCoverageVerification` runs (part of `check` and `build`) | The build fails with "Rule violated … lines covered ratio is X, but expected minimum is 0.70", so the CI job fails |
| 3 | PostgreSQL 16 with the real schema, two accounts | An admin, a driver, an owner and an admin of the other account call the adapter | Each sees only their vehicles, sorted by plate; vehicles without a GPS device are left out; all columns map to the domain |
| 4 | Redis with `vehicle:<id>:state` hashes | The adapter reads a state 15 s, 30 s and 60 s old | Online only under 30 s; speed and heading may be missing; no hash = no live state |
| 5 | The whole `core-api` with real PostgreSQL, MongoDB and Redis | `GET /api/v1/vehicles` with a token of each role, and without a token | 200 with the right vehicles and live state; 401 with `UNAUTHORIZED` without a token |
| 6 | Same application | `GET /actuator/health` | `UP`, with `db`, `mongo` and `redis` each `UP` |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Use case (and the domain records it returns), controller mapping and 401 | JUnit 5, AssertJ | CI on every PR (and locally without Docker) |
| Integration | `JdbcVehicleCatalogAdapter`, `RedisLiveStateAdapter` | Testcontainers | CI on every PR (locally with Docker Desktop) |
| Functional (API) | `GET /api/v1/vehicles`, `/actuator/health` | Spring Boot Test + MockMvc + Testcontainers | CI on every PR |

Result on Dec 10: 62 tests in `core-api` (34 before + 28 new), 0 failures. Without Docker:
21 skipped (all container tests), build still green.

## 6. Observability (ODD)

Not applicable (test code). The functional test proves that `/actuator/health` (read by the
load balancer) reports PostgreSQL, MongoDB and Redis correctly.

## 7. QA and production impact

- **Validation in QA:** nothing is deployed. The `Backend (Gradle)` job of the PR to `test`
  and to `main` runs the same tests; the `jacoco-report` artifact shows the coverage.
- **Promotion to production:** with the weekly `test` → `main` PR.
- **Configuration per environment:** none.
- **Rollback:** revert the PR. No runtime change.

## 8. Risks and open points

- **Required check:** the Jira task asks for the job to be mandatory on PRs to `dev`, `test`
  and `main`. This is a branch protection rule in GitHub (Settings → Branches), owned by
  Bruno Sampedro. **To confirm** after the merge. The `changes` job skips `Backend (Gradle)`
  when no backend file changed; a required check needs to tolerate that skip.
- CI time: the first run pulls three images (about 1 minute more).
- Windows: Docker Desktop must be running for the container tests; if not, they are skipped.

## 9. Links

- Jira: FTW-55 (after FTW-43 and FTW-57)
- Confluence: 8.1 QA test plan, 5.1 PostgreSQL schema, 5.3 Redis keys, ADR-021
- Pull request: <link when opened>
