# FTW-57: Hexagonal structure of the backend and ArchUnit rules

| Field | Value |
| --- | --- |
| Jira | [FTW-57](https://brunosapedro123.atlassian.net/browse/FTW-57) |
| Owner | Daniel Tumbaco (Architect) |
| Sprint | Sprint 3 – Live Fleet Tracking |
| Spec status | Implemented |
| Course requirement | #15 Architectures (Hexagonal) and #10 Design principles (SOLID) |
| Product requirement | none (code structure for every backend story) |
| Branch | `feature/FTW-57-archunit-hexagonal` |

## 1. Context

ADR-016 chose Hexagonal architecture (ports and adapters) for the backend, and ADR-029 says
that ArchUnit rules check it. FTW-129 (Bruno, PR #51) already moved `core-api` to
`apps/backend/services/core-api` and split it into layers:

| Layer | Package (`com.fleetpulse.coreapi.…`) | Today |
| --- | --- | --- |
| Domain | `domain.vehicle` | `VehicleSummary`, `GpsDeviceInfo`, `LiveState`, `VehicleWithLiveState` |
| Application | `application.usecase`, `application.port.out` | `ListVisibleVehiclesUseCase`, `VehicleCatalogPort`, `LiveStatePort` |
| Adapters in | `adapters.in.web` | `VehicleListController` |
| Adapters out | `adapters.out.persistence`, `adapters.out.redis` | `JdbcVehicleCatalogAdapter`, `RedisLiveStateAdapter` |
| Other adapters | `adapters.security`, `adapters.config` | Keycloak resource server and CORS (FTW-56), Spring wiring |

Nothing stopped a developer from breaking the layers: a JPA `@Entity` or a Spring
`@Service` in `domain` or `application` compiled and passed CI. This task adds the rules that
make the build fail, so FTW-59 (Redis and MongoDB, Bruno) and every later task keep the shape.

Depends on: ADR-016, ADR-029, Confluence 4.4 C4 Components, FTW-35, FTW-12, FTW-129.

## 2. Requirement

- **Course requirement:** #15 Hexagonal architecture, enforced by a test; #10 SOLID
  (dependency inversion and interface segregation are checked, not only written).
- **In scope:**
  - ArchUnit (`com.tngtech.archunit:archunit-junit5`) in the version catalog and in the
    core-api tests.
  - Six rules over the production classes of core-api.
  - A test that proves the rules fail on broken classes (criterion 1 of the card).
  - ADR-016 and ADR-029 updated with the real packages and classes.
  - Hexagonal diagram in Confluence 4.4 (criterion 2 of the card).
- **Out of scope:** moving code (done in FTW-129); rules for `gps-gateway`, `api-gateway` and
  `assistant` (they have no layers yet; the same rules can be copied when they get business
  code); the frontend MVVM rules (ADR-016, frontend tasks).

## 3. Contract

Infrastructure and tooling only. No API, event or UI change.

| File | Change |
| --- | --- |
| `gradle/libs.versions.toml` | `archunit = "1.5.1"` and library `archunit-junit5` |
| `apps/backend/services/core-api/build.gradle.kts` | `testImplementation(libs.archunit.junit5)` |
| `core-api/src/test/.../architecture/HexagonalRules.java` | The six rules |
| `core-api/src/test/.../architecture/HexagonalArchitectureTest.java` | Runs the rules on `com.fleetpulse.coreapi` (production classes only) |
| `core-api/src/test/.../architecture/HexagonalRulesCatchViolationsTest.java` + `fixture/` | Proves the rules fail on broken classes |

Rules (`HexagonalRules`):

| # | Rule | Why |
| --- | --- | --- |
| R1 | `domain` does not depend on Spring, JPA (`jakarta.persistence`), Hibernate, Jackson, MongoDB, Lettuce or AWS | The domain is plain Java |
| R2 | `domain` does not depend on `application` or `adapters` | The domain is the center |
| R3 | `application` does not depend on the frameworks of R1 | Use cases are plain Java; `adapters.config` wires them |
| R4 | `application` does not depend on `adapters` | Dependency inversion: use cases only see ports |
| R5 | Every class in `application.port` is an interface | Interface segregation: a port is a contract |
| R6 | Onion model: `adapters.in`, `adapters.out`, `adapters.security` and `adapters.config` do not use each other; inner layers never use outer layers | Adapters stay replaceable |

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The code of `dev` | `./gradlew :backend:services:core-api:test` | The six rules pass |
| 2 | A domain class annotated with `jakarta.persistence.Entity` | The tests run (locally or in CI) | The build fails with `Architecture Violation … is annotated with <jakarta.persistence.Entity>` |
| 3 | A use case annotated with Spring `@Service` | The tests run | R3 fails |
| 4 | A pull request to `dev`, `test` or `main` that changes `backend/` or `gradle/` | CI job **Backend (Gradle)** runs `./gradlew build` | The rules run; a violation blocks the merge (QA and PROD) |
| 5 | Confluence 4.4 | It is opened | It shows the hexagonal view of core-api and the table of rules |

Note: ArchUnit reads the compiled bytecode. An **unused** `import` disappears when Java compiles,
so it is not a violation; using the class (annotation, field, parameter, call) is.

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit (architecture) | R1–R6 on the production classes | ArchUnit + JUnit 5 | CI on every PR (`./gradlew build`) |
| Unit (rules) | R1 fails on `fixture.domain.JpaVehicleEntity`, passes on `fixture.domain.PlainVehicle`; R3 fails on `fixture.application.SpringUseCase` | ArchUnit `ClassFileImporter` + AssertJ | CI on every PR |
| Manual | Add `@Entity` to `domain.vehicle.VehicleSummary`, run the tests, see the failure, undo | Gradle | Local |

The fixtures are only in the test sources; `HexagonalArchitectureTest` uses
`ImportOption.DoNotIncludeTests`, so it never sees them.

## 6. Observability (ODD)

Not applicable: no runtime code. The evidence is the JUnit report
(`build/reports/tests/test/index.html`) and the CI job log.

## 7. QA and production impact

- **Validation in QA:** nothing changes at runtime. The check is the green CI job on the PR to
  `test`.
- **Promotion to production:** with the weekly `test` → `main` PR (Confluence 6.1).
- **Configuration per environment:** none.
- **Rollback:** revert the PR. No data or images change.

## 8. Risks and open points

- A rule that is too strict can block a valid design (for example Jackson annotations on a
  domain record). The answer is a mapper in the adapter, not a weaker rule; changing a rule
  needs a review from the architect role.
- FTW-59 must put the Redis and MongoDB code in `adapters.out` and expose it through ports in
  `application.port.out`.

## 9. Links

- Jira: FTW-57 (blocks FTW-59)
- Confluence: 4.4 C4 Components - Spring Boot backend (section "Hexagonal view of the Core API")
- ADR: ADR-016, ADR-029
- Pull request: <link when opened>
