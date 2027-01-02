# 6.1 CI/CD (FTW-42)

Confluence page 6.1. This file lists what **Bruno has to create by hand in
GitHub** — the workflows in this repo cannot create secrets, environments or
branch protection for themselves.

Workflows (all actions pinned to a full commit SHA):

| File | Trigger | What it does |
| --- | --- | --- |
| `.github/workflows/ci.yml` | every PR to `dev`, `test`, `main` and every push to `main` | `Frontend (pnpm / turbo)` (lint, typecheck, build, Vitest `lcov` coverage) and `Backend (Gradle)` (`./gradlew build jacocoTestReport`) in parallel, followed by `Quality analysis` (SonarCloud scan reusing those artifacts; see [sonarqube.md](sonarqube.md)) |
| `.github/workflows/commitlint.yml` | every PR to `dev`, `test`, `main` | validates Conventional Commits + Jira key (`Commit messages`) |
| `.github/workflows/deploy.yml` | push to `test` (QA) and push to `main` (production) | discover every `Dockerfile` (backend services and front-end apps) → build/push images to Docker Hub. Publishing the moving tags **is** the deploy: the replicas' `fleetpulse-sync` timer pulls the branch and the images (no SSH) |
| `.github/workflows/security.yml` | PRs to `refactor`, `dev`, `test`, `main` (docs-only diffs skipped) and manual dispatch | `pnpm audit` (report only). Not a required check yet (FTW-101) |

## 1. Secrets to create

Repo → Settings → Secrets and variables → Actions → **New repository secret**.

| Secret | Value | Used by |
| --- | --- | --- |
| `DOCKERHUB_USERNAME` | Docker Hub user/namespace | `deploy.yml` (image tags + login) |
| `DOCKERHUB_TOKEN` | Docker Hub **access token** (not the password) | `deploy.yml` (login) |
| `SONAR_TOKEN` | SonarCloud analysis token (see [sonarqube.md](sonarqube.md)) | `ci.yml` (`Quality analysis`) |
| `NVD_API_KEY` | NVD API key ([request one](https://nvd.nist.gov/developers/request-an-api-key)) | `security.yml` (`Dependency-Check`), and local runs (`nvdApiKey` in `%USERPROFILE%\.gradle\gradle.properties` or `NVD_API_KEY`). Optional but recommended: without it the NVD update is slow and may be throttled |

There is no host or SSH secret any more (FTW-48): CI only pushes images, and the
replicas pull them by themselves. The pipeline never opens an SSH session; see
the [AWS deploy runbook](aws-deploy-runbook.md) for access and troubleshooting.

> No secret value belongs in the repo: only placeholder names in
> `infra/.env.example`. Nothing here is ever printed by the workflows.

### Security scans (FTW-101)

`security.yml` does not block a merge: none of its jobs is in the required
status checks of the rulesets.

| Job | Blocks? | Where to look |
| --- | --- | --- |
| `Dependency-Check` | Post-merge (`dev`/`test`), weekly, manual — only on CVSS >= 9 (`failBuildOnCVSS` in `build.gradle.kts`); PRs run locally | Gradle log, `dependency-check-reports` artifact and **Security → Code scanning** (SARIF) |
| `pnpm audit` | No (`continue-on-error`, report only) | Job log and the `pnpm-audit` artifact (`pnpm-audit.json`) |

The OWASP ZAP scans run in `newman.yml` after the Postman collection, against the local stack. The web
pages of `infra/compose.zap.yaml` are scanned without a session; then `zap-api-scan.py` scans the bundled
OpenAPI contract with the local admin token. `newman.yml` bundles `packages/api-contract/openapi.yaml`
with the workspace `@redocly/cli` into the git-ignored `.zap/openapi.bundled.yaml`, masks the token, and
caps the active scan at 3 minutes because access tokens live 5 minutes. API mode refuses any target that
is not `localhost`, `127.0.0.1` or `host.docker.internal`. It fails only with a high finding, and the
reports (`<page>.*`, `api.*`) are the `zap-report` artifact. To run it on your computer, copy
`.env.zap.example` to `.env.zap`, configure `ZAP_TARGET_URL` (and optional credentials; for API mode also
`ZAP_OPENAPI_FILE` and `ZAP_MAX_SCAN_MINUTES`), bundle
`pnpm --filter @fleetpulse/api-contract exec redocly bundle openapi.yaml -o ../../.zap/openapi.bundled.yaml`,
and run `pnpm security:zap` (uses `.zap/rules.tsv` and writes reports to `.zap/reports/`).
See [`docs/specs/FTW-101.md`](../specs/FTW-101.md) for rule format and thresholds.

#### Run the scans locally before a PR

See [docs/devops/dependency-check.md](dependency-check.md) for the full local setup (`nvdApiKey` in `%USERPROFILE%\.gradle\gradle.properties`, heap settings, and report paths). Quick commands from the repo root:

```powershell
.\gradlew dependencyCheckAnalyze --no-daemon "-Dorg.gradle.jvmargs=-Xmx4g"
pnpm audit --audit-level=high
pnpm security:zap
```

## 2. Environments to create

Repo → Settings → Environments. `deploy.yml` references them with
`environment:`, so a job cannot run until the environment exists.

| Environment | Protection rules | Secrets (per environment) |
| --- | --- | --- |
| `qa` | none initially; add *Required reviewers* later if the team wants a manual gate | `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN` (repo-level secrets are inherited, per-environment ones win) |
| `prod` | **Required reviewers** → add Bruno. This is the manual approval for production | `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN` |

Because `environment:` is set, the `prod` job waits for approval before
building and deploying. That is the production gate described in 6.1.

## 3. Branch protection

Repo → Settings → Branches → Add branch rule for **each** of `dev`, `test`,
`main`:

- Require a pull request before merging → **1 approval**.
- Require status checks to pass → select **`Frontend (pnpm / turbo)`**,
  **`Backend (Gradle)`**, **`Quality analysis`** (from `ci.yml`; on `dev` and `test`)
  and **`Commit messages`** (from `commitlint.yml`).
- Require conversation resolution before merging.
- Do **not** allow force pushes or deletions.

Branch model (6.1): every feature branch is cut from `dev`
(`feature/FTW-<n>-<short-name>`), PRs go `dev` → `test` → `main`, and the
`test` → `main` promotion is a **weekly** PR approved by Thursday 18:00.

## 4. Docker images

`deploy.yml` builds one image per **Dockerfile found in the repo**:

- `apps/backend/services/*` (via `apps/backend/Dockerfile`, `SERVICE=<service>`) → `<DOCKERHUB_USERNAME>/fleetpulsebackend`
- `apps/*/Dockerfile` → `<DOCKERHUB_USERNAME>/fleetpulsefrontend`

```
<DOCKERHUB_USERNAME>/fleetpulsebackend:<service>-<full commit sha>
<DOCKERHUB_USERNAME>/fleetpulsebackend:<service>-qa          # or -prod
<DOCKERHUB_USERNAME>/fleetpulsefrontend:fleet-app-<full commit sha>
<DOCKERHUB_USERNAME>/fleetpulsefrontend:fleet-app-qa        # or -prod
```

The list is discovered at runtime, so adding a Dockerfile is enough to publish a
new image — no workflow edit. The tag prefix is the directory name for backend
services (`core-api`, `gps-gateway`, ...) and `<dir>-app` for front-end apps, so
`apps/web` is published as `fleet-app`, the tag `FLEET_APP_IMAGE`
uses in `infra/terraform/envs/*/variables.tf`.

Backend Dockerfiles live next to each service:

| Service | File | Port (4.2) |
| --- | --- | --- |
| `core-api` | `apps/backend/Dockerfile` (`SERVICE=core-api`) | 8081 |
| `gps-gateway` | `apps/backend/Dockerfile` (`SERVICE=gps-gateway`) | 8080, TCP 5023 |
| `api-gateway` | `apps/backend/Dockerfile` (`SERVICE=api-gateway`) | 8080 |
| `assistant` | `apps/backend/Dockerfile` (`SERVICE=assistant`) | 8080 |

All four are multi-stage (Temurin 21 JDK → Temurin 21 JRE), copy only the
`*-SNAPSHOT.jar` (so the `-plain.jar` never lands in the image) and run as the
unprivileged `fleetpulse` user. `.dockerignore` keeps `node_modules`,
`**/build/` and `.git` out of the build context.

Front-end apps are published too: `apps/*/Dockerfile` goes to
`<DOCKERHUB_USERNAME>/fleetpulsefrontend` with the `<dir>-app` prefix, so
`apps/web` produces `fleet-app-qa` / `fleet-app-prod`. The image is
configured at runtime through the `PUBLIC_*` environment variables of the
compose service, so the same image runs in both environments.

### 4.1 Tag scheme (CI vs. manual)

- **CI (`deploy.yml`):** follows *Build Once, Deploy Many*. On `test` (QA), builds changed services once and tags `<svc>-v<run_number>`, `<svc>-<full-commit-sha>` and `<svc>-qa`. On `main` (production), never rebuilds: promotes the exact `<svc>-qa` manifest digest via `docker buildx imagetools create` to `<svc>-prod`, `<svc>-<MAJOR.MINOR.PATCH>` (refusing to overwrite an existing release tag — bump `VERSION` first), `<svc>-v<run_number>` and `<svc>-<full-commit-sha>`, skipping services whose prod digest already matches QA.
- **Manual runbook (`manual-deploy.md`):** tags images with `qa-<short-sha>` and promotes the exact same digest to `prod-<short-sha>` via `docker buildx imagetools create`.

### 4.2 How the images reach `compose.qa/prod.yaml`

The compose files interpolate the image variables before their
`fleetpulse-<svc>:<env>` defaults:

| Compose variable | Default in compose file | Terraform `images` default (FTW-48) |
| --- | --- | --- |
| `CORE_API_IMAGE` | `fleetpulse-core-api:qa` / `:prod` | `bnsampedro/fleetpulsebackend:core-api-qa` / `-prod` |
| `GPS_GATEWAY_IMAGE` | `fleetpulse-gps-gateway:qa` / `:prod` | `bnsampedro/fleetpulsebackend:gps-gateway-qa` / `-prod` |
| `API_GATEWAY_IMAGE` | `fleetpulse-api-gateway:qa` / `:prod` | `bnsampedro/fleetpulsebackend:api-gateway-qa` / `-prod` |
| `ASSISTANT_IMAGE` | `fleetpulse-assistant:qa` / `:prod` | `bnsampedro/fleetpulsebackend:assistant-qa` / `-prod` |
| `FLEET_APP_IMAGE` | `fleetpulse-fleet-app:qa` / `:prod` | `bnsampedro/fleetpulsefrontend:fleet-app-qa` / `-prod` |

The replicas read those variables from the `.env` that `fleetpulse-sync`
rebuilds from SSM on every tick, so they follow the **moving tags** `-qa` /
`-prod` and pick up whatever `deploy.yml` published last. Pin an exact
`<svc>-<sha>` in SSM only for a rollback. `cms`, `landing` and `customer-page`
have no Dockerfile yet; their defaults stay untouched until they are published.

## 5. Deploy step (no SSH)

`deploy.yml` has no deploy job: pushing the images is the deploy. Each replica
bootstrapped by Terraform (FTW-48,
`infra/terraform/modules/environment/user_data.sh.tftpl`) clones the repository
to `/opt/fleetpulse/repo` and enables the `fleetpulse-sync` systemd timer, which
every 5 minutes:

```bash
# 1. Fast-forward the clone to the environment branch (test for QA, main for prod)
git fetch --depth 1 origin "$FP_BRANCH" && git reset --hard FETCH_HEAD

# 2. Rebuild /opt/fleetpulse/.env from SSM (/fleetpulse/<env>/env/*)
aws ssm get-parameters-by-path --path "/fleetpulse/$FP_ENV/env/" --with-decryption ...

# 3. Pull the moving tags just published and recreate what changed
#    (REPO=/opt/fleetpulse/repo)
docker compose --env-file /opt/fleetpulse/.env \
  -f "$REPO/infra/compose.$FP_ENV.yaml" -f "$REPO/infra/compose.aws.yaml" pull
docker compose ... up -d --remove-orphans
```

So a merge into `test` / `main` reaches the servers within five minutes of the
images landing on Docker Hub. Application secrets live in SSM
(`/fleetpulse/<env>/...`), never in the repo; the only secret CI holds is the
Docker Hub token it pushes images with. If the stack does not update, check
`journalctl -u fleetpulse-sync` and `/var/log/fleetpulse-bootstrap.log` on the
instance (see the [AWS deploy runbook](aws-deploy-runbook.md)).

## 6. Validation already run

```text
pnpm install --frozen-lockfile              -> exit 0 (328 packages, lockfile up to date)
pnpm turbo run lint test build              -> 12/12 tasks successful, 3.4s
./gradlew build                             -> BUILD SUCCESSFUL, 28 tasks
actionlint ci.yml deploy.yml                -> 0 errors in 2 files
npx @action-validator/cli ci.yml            -> exit 0
npx @action-validator/cli deploy.yml        -> exit 0
docker compose -f infra/compose.yaml config -q -> exit 0
```

`actionlint` could not run its `shellcheck`/`pyflakes` rules locally (those
binaries are not installed); GitHub's `ubuntu-latest` runners include
`shellcheck`, so the `run:` blocks get the extra pass on the first CI run.

## 7. References

- Confluence 6.1 (delivery pipeline) and 6.2 (AWS infrastructure).
- `docs/devops/6.1-pipeline.md`, `docs/devops/6.2-infrastructure.md`.
- actionlint: https://github.com/rhysd/actionlint
- Docker Hub access tokens: https://hub.docker.com/settings/security
