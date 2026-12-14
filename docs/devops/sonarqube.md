# SonarCloud Setup and Usage

FleetPulse uses SonarCloud for static analysis and test-coverage tracking through the `Quality analysis` job of the
[CI workflow](../../.github/workflows/ci.yml). That job is the **quality gate** of the repository: a failing analysis
blocks the merge into `dev`, `test` and `main`.

Both languages are analyzed in the same scan without duplicating test runs:

- **Java** (Spring services and shared libraries): sources are discovered by the Gradle plugin; compiled classes and
  JaCoCo XML reports (`apps/backend/build-logic`, `fleetpulse.java-conventions`) are reused from the `Backend (Gradle)` job.
- **TypeScript** (`apps/web`, `apps/customer`, `apps/landing`,
  `packages/ui`): sources and tests are configured on the root `build.gradle.kts`, and Vitest `lcov` reports
  are reused from the `Frontend (pnpm / turbo)` job.

## Trigger and Artifact-Reuse Behavior

`ci.yml` triggers on:

| Event | Branches |
| --- | --- |
| `push` | `main` |
| `pull_request` (`opened`, `synchronize`, `reopened`, `ready_for_review`) | `dev`, `test`, `main` |

> **Why `push` runs only on `main`:** SonarQube Cloud's **Free Plan** allows Pull Request analysis and decoration against
> any target branch (`dev`, `test`, `main`), but restricts branch (`push`) analysis to the project's `main` branch
> (`Organization is not allowed to access data from non main branches`). Running `push` only on `main` avoids that Free
> Plan `403` error and saves post-merge GitHub Actions minutes on `dev` and `test` (whose code was already validated on
> the pull request).

To save GitHub Actions minutes while keeping required checks green:

1. **`Detect changed areas` (`changes`)** checks `git diff`:
   - **Docs-only changes** (`docs/**`, `*.md`): `frontend`, `backend` and `sonar` all evaluate to `false`, so the heavy
     jobs are skipped in a few seconds.
   - **Draft pull requests**: `sonar` stays `false` while the PR is in draft; marking it **Ready for review** fires
     `ready_for_review` and runs `Quality analysis`.
   - **Pull requests with code changes**: runs only the affected language job(s) (`Frontend` and/or `Backend`), then
     runs `Quality analysis`.
   - **Pushes to `main` with code changes**: runs both `Frontend` and `Backend` so the `main` branch baseline in
     SonarCloud always retains full Java + TypeScript coverage.
2. **`Frontend (pnpm / turbo)`** runs `lint`, `typecheck`, `build` and `pnpm turbo run test -- --coverage` once (with
   `.turbo/cache` restoring `coverage/lcov.info` for untouched packages) and uploads `frontend-coverage` (1-day
   retention).
3. **`Backend (Gradle)`** runs `./gradlew build jacocoTestReport` once and uploads `backend-sonar` (compiled classes +
   test/JaCoCo XML reports, 1-day retention).
4. **`Quality analysis` (`sonarqube`)** downloads the produced artifacts and runs `./gradlew sonar` (or
   `./gradlew testClasses sonar` on a frontend-only PR so SonarJava has bytecode without running JUnit or packaging
   `bootJar`s), passing `-Dsonar.qualitygate.wait=true`.

## Required Checks

`Quality analysis` (GitHub Actions, integration ID `15368`) is a required status check in the GitHub rulesets of `dev`
and `test`, alongside `Frontend (pnpm / turbo)`, `Backend (Gradle)` and `Commit messages`. A red analysis blocks the
merge button; `main` only receives pull requests from `test`, which are already gated.

> Note: The SonarQubeCloud GitHub App (`sonarqubecloud[bot]`, integration ID `12526`) also posts PR decoration comments
> and a `SonarCloud Code Analysis` check directly from SonarCloud's servers.

## SonarCloud Configuration

1. The project exists under the `sampedro2002` organization with key `sampedro2002_fleetpulse` (or the values of
   `SONAR_ORGANIZATION` and `SONAR_PROJECT_KEY`).
2. **Automatic Analysis is off** (**Project > Administration > Analysis Method**). Automatic Analysis does not import
   JaCoCo or Vitest `lcov` coverage and rejects CI-based scans if left enabled.
3. **Branch analysis on Free Plan**: `main` is the single analyzed branch on the SonarQube Cloud Free Plan; pull
   requests to `dev`, `test` and `main` are analyzed as pull requests and compared against `main`. (Tracking `dev` and
   `test` as separate long-lived branches in SonarCloud requires a paid Team plan.)
4. A token is generated in **My Account > Security** and stored as `SONAR_TOKEN` in GitHub.

### Quality Gate

The project uses the built-in **"Sonar way"** gate:

| Metric | Condition on new code |
| --- | --- |
| Coverage | >= 80% |
| Duplicated lines | <= 3% |
| Maintainability / Reliability / Security ratings | A |
| Security hotspots reviewed | 100% |

The gate measures **new code only**: existing code with low coverage never blocks a pull request, only the lines the
pull request changes.

**The 20-line rule:** when a pull request adds fewer than 20 new lines, SonarCloud ignores the coverage and duplication
conditions. A tiny change can therefore never fail the gate for lack of tests; anything at or above 20 new lines must
meet the 80% coverage condition.

Changing the threshold needs a custom quality gate in SonarCloud (**Project > Administration > Quality Gate**): the 80%
value is the team's decision, not a repository setting.

## GitHub Configuration

Configure the following in the GitHub repository under **Settings > Secrets and variables > Actions** (and under
**Dependabot** secrets if Dependabot opens PRs against protected branches).

### Secrets (**Secrets** tab)

- `SONAR_TOKEN` (required): analysis token generated in SonarCloud.
- `SONAR_HOST_URL` (optional): SonarCloud base URL. Defaults to `https://sonarcloud.io` if unset.

The job validates `SONAR_TOKEN` before running Gradle and fails fast if it is empty.

### Variables (**Variables** tab)

- `SONAR_ORGANIZATION` (optional): SonarCloud organization key. Defaults to `sampedro2002` if unset.
- `SONAR_PROJECT_KEY` (optional): SonarCloud project key. Defaults to `sampedro2002_fleetpulse` if unset.

## Where the Settings Live

| Setting | File |
| --- | --- |
| Triggers, path filters, artifact reuse, Quality Gate wait | `.github/workflows/ci.yml` (`sonarqube` job) |
| Java sources and JaCoCo XML reports | `apps/backend/build-logic/src/main/kotlin/fleetpulse.java-conventions.gradle.kts` |
| Frontend sources, tests, exclusions and lcov paths | `build.gradle.kts` (root, `sonar { properties { ... } }`) |
| Frontend coverage reporters and `coverage/` directory | `vite.config.ts` / `vitest.config.ts` of each frontend package |
| SonarQube plugin and scanner versions | `gradle/libs.versions.toml` |

## Running Locally

Run the frontend coverage and the Gradle analysis in order. `coverage/` and `build/` are git-ignored, so nothing from
an analysis is committed.

### PowerShell

```powershell
pnpm install
pnpm turbo run test '--' --coverage        # quote '--': Windows PowerShell 5.1 drops a bare '--' before native commands
$env:SONAR_TOKEN = "your-sonar-token"
$env:SONAR_HOST_URL = "https://sonarcloud.io"
.\gradlew build jacocoTestReport sonar "-Dsonar.projectKey=sampedro2002_fleetpulse" "-Dsonar.organization=sampedro2002"   # quotes are required in PowerShell
```

### Bash

```bash
pnpm install
pnpm turbo run test -- --coverage          # writes frontend/**/coverage/lcov.info
export SONAR_TOKEN="your-sonar-token"
export SONAR_HOST_URL="https://sonarcloud.io"
./gradlew build jacocoTestReport sonar -Dsonar.projectKey=sampedro2002_fleetpulse -Dsonar.organization=sampedro2002
```

`build` compiles the Java modules and runs their tests; `jacocoTestReport` writes the XML report in each tested
module's `build/reports/jacoco/test/` directory. A full local run needs both the frontend `coverage/lcov.info` files
and the JaCoCo XML files, otherwise SonarCloud reports zero coverage for that language.

`pnpm turbo run test` without `-- --coverage` still works and stays fast for day-to-day development.

## Troubleshooting

- **`SONAR_TOKEN secret is not set`**: add the secret in Actions (and Dependabot secrets if triggered by Dependabot).
- **"You are not authorized to run analysis"**: Automatic Analysis is still enabled in SonarCloud.
- **TypeScript coverage is 0%**: `coverage/lcov.info` is missing for a package, meaning its `test` script was not run
  with `--coverage` or `@vitest/coverage-v8` is not installed in that package.
- **"Organization is not allowed to access data from non main branches"**: SonarQube Cloud Free Plan only allows branch
  (`push`) scans on `main`; keep `push` restricted to `[main]` unless the organization is upgraded to the Team plan.
