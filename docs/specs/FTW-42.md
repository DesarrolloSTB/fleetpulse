# FTW-42: Set up GitHub Actions CI/CD pipelines for QA and production

Retroactive spec (SDD template, `specs/_template.md`), required by FTW-36. The task was merged
before its spec existed, so this file is written from the merged code and records what is
still open. A point without evidence in the repository is marked **To confirm**.

| Field | Value |
| --- | --- |
| Jira | [FTW-42](https://brunosapedro123.atlassian.net/browse/FTW-42) |
| Owner | Bruno Sampedro (DevOps/SRE) |
| Sprint | Sprint 2 – Platform Foundation |
| Spec status | Implemented (retroactive) |
| Course requirement | #8 (Jira label `req-08`; Confluence 1.3 Scope and technology checklist) |
| Product requirement | Supports NFR-06 (reviewed PRs and automated build) |
| Branch | `feature/FTW-42-ci-cd` (merged into `dev` with PR #11) |

## 1. Context

FTW-9 designed the delivery flow (Confluence 6.1 Containers, CI/CD and PR workflow): feature
branches from `dev`, PRs `dev` → `test` → `main`, and a weekly production PR approved by
Thursday 18:00. Before this task the repository had no `.github/workflows/` and no PR template.
The Jira text was written for the prototype (`mvn test`, `npm run build`, one root
`Dockerfile`); the monorepo uses pnpm with Turborepo, Gradle and one Dockerfile per service.

## 2. Requirement

- **Course requirement:** #8 (see Confluence 1.3): CI/CD for QA and production.
- **Product requirement:** NFR-06.
- **In scope:** CI on every PR and push, image build and push to Docker Hub, deploy to QA on
  `test` and to production on `main`, PR template, and the documented manual steps (secrets,
  environments, branch protection).
- **Out of scope:** the AWS hosts (FTW-40, FTW-48), images for the frontend apps (no
  Dockerfile yet), dependency and security scans (FTW-101).

## 3. Contract

| Area | Contract |
| --- | --- |
| CI | `.github/workflows/ci.yml`: on every PR and push to `dev`, `test`, `main`; job `Frontend (pnpm / turbo)` runs `pnpm install --frozen-lockfile` and `pnpm turbo run lint test build` with the `.turbo/cache` cache; job `Backend (Gradle)` runs `./gradlew build` |
| Deploy | `.github/workflows/deploy.yml`: on push to `test` (environment `qa`) and `main` (environment `prod`); finds `backend/*/Dockerfile`, builds and pushes `<user>/fleetpulse-<service>:<sha>` and `:qa` / `:prod` to Docker Hub, then deploys over SSH with `docker compose -f infra/compose.<env>.yaml pull` and `up -d` |
| Images | Multi-stage, non-root Dockerfiles in `backend/core-api`, `backend/gps-gateway`, `backend/api-gateway`, `backend/assistant`; `.dockerignore` at the root |
| Actions | Every action pinned to a full commit SHA |
| PR template | `.github/pull_request_template.md` with Jira key, **SDD Spec**, environment, CI checks and test checklist |
| Secrets | `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN`, `QA_HOST`, `PROD_HOST`, `SSH_KEY`, optional `SSH_USER`, created by hand in GitHub (`docs/devops/ci-cd.md`) |

## 4. Acceptance criteria

The checklist of the Jira task, written as Given / When / Then. Checked on 2026-12-01 against
`dev` at `f1f4bf2`.

| # | Given | When | Then | Status |
| --- | --- | --- | --- | --- |
| 1 | A pull request | It is opened or updated | Tests, build and lint run | Met, adapted to the monorepo: `ci.yml` runs `pnpm turbo run lint test build` and `./gradlew build` instead of `mvn test` and `npm run build` |
| 2 | A change in a backend service | The deploy workflow runs | An image is built from that service's Dockerfile | Met in code: `deploy.yml` with the four Dockerfiles (one per service instead of the single prototype `Dockerfile`) |
| 3 | A merge to `test` | The deploy workflow runs | QA is updated by itself | **To confirm:** the job exists, but `test` still has only the initial commit and the QA host does not exist yet (FTW-40, FTW-48), so it has never run |
| 4 | A merge to `main` | The deploy workflow runs and the `prod` reviewer approves | Production is updated | **To confirm:** same as criterion 3, plus the `prod` environment with required reviewers created by hand |
| 5 | A protected branch | Someone merges without approval or with red checks | GitHub refuses it | **To confirm:** branch protection is a GitHub setting, not a file; it is documented in `docs/devops/ci-cd.md` section 3 but cannot be checked from the repository |
| 6 | A new PR | The author opens it | The template asks for the Jira key and the SDD spec | Met: `.github/pull_request_template.md` |
| 7 | A test PR (Definition of done) | It is opened | The pipeline runs, and a merge to `test` deploys to QA | Partly met: CI runs are reported in the Jira development panel; the QA deploy is pending criterion 3 |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Static | Workflow syntax and expressions | `actionlint`, `@action-validator/cli` | Run by the author (results in `docs/devops/ci-cd.md` section 6) |
| Build | Frontend lint, test and build; backend build | `pnpm turbo run lint test build`, `./gradlew build` | CI on every PR |
| Compose | Compose files are valid | `docker compose -f infra/compose.yaml config -q` | Run by the author |
| End to end | A merge to `test` updates QA with the new image sha | GitHub Actions run and `docker compose ps` on the host | QA environment, once it exists |

## 6. Observability (ODD)

The GitHub Actions run logs and the Jira development panel (builds per issue) are the signal.
A failed deploy exits with a clear message (`docs/devops/ci-cd.md` section 5). No alerting on
failed pipelines is configured: **To confirm** if the team wants one.

## 7. QA and production impact

- **Validation in QA:** after the first merge to `test`, the `deploy` workflow must push the
  images with the commit sha and the QA host must run them (`docker compose ps`).
- **Promotion to production:** the weekly `test` → `main` PR approved by Thursday 18:00
  (Confluence 6.1); the `prod` environment waits for the required reviewer before deploying.
- **Configuration per environment:** GitHub environments `qa` and `prod`, their secrets, and
  the host `.env` created once per server from `.env.example`.
- **Rollback:** re-run the deploy of the previous commit (images are tagged with the sha) or
  revert the merge commit.

## 8. Risks and open points

- **Never run end to end:** depends on the AWS hosts (FTW-40, FTW-48) and on the manual GitHub
  setup (secrets, environments, branch protection).
- **Frontend apps are not deployed:** `apps/*` have no Dockerfile yet (`docs/devops/ci-cd.md`
  section 4).
- **Jira text outdated:** it still names `mvn test`, `npm run build` and the prototype
  `Dockerfile`. Proposal: update the checklist to the monorepo commands.

## 9. Links

- Jira: [FTW-42](https://brunosapedro123.atlassian.net/browse/FTW-42); depends on FTW-9, FTW-40
- Confluence: 6.1 Containers, CI/CD and PR workflow; 6.2 AWS cloud infrastructure
- Commits: `e44f374` CI and deploy workflows; `a5666df` Dockerfiles; `4cac04c` CI/CD docs
- Pull request: #11 (`feature/FTW-42-ci-cd` → `dev`)
