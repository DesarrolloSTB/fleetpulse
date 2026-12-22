# Manual Deployment Runbook (QA and PROD)

This runbook covers the manual Docker Hub build, QA deployment, PROD promotion (re-tag without rebuild), rollback, Keycloak redirect setup, and local full-stack run (FTW-47).

> For automated CI/CD workflows, see [CI/CD](ci-cd.md).
> Manual and CI releases use the same images and tags ([FTW-125](../specs/FTW-125.md)): `docker.io/bnsampedro/fleetpulsebackend` and `docker.io/bnsampedro/fleetpulsefrontend`, tagged `<service>-<sha>` and `<service>-qa` in QA, `<service>-<VERSION>` and `<service>-prod` in PROD. A merge to `test` already publishes the QA tags through `deploy.yml`; build by hand only when that run failed.

---

## 1. Prerequisites

1. **Docker Hub access token** (never commit tokens or `.env` files to git):
   ```bash
   podman login docker.io
   ```
   Use your own Docker ID and paste your personal access token at the password prompt. Your Docker ID needs push access to `bnsampedro/fleetpulsebackend` and `bnsampedro/fleetpulsefrontend`. If you use Docker locally, use `docker login --username YOUR_DOCKER_ID`.
2. **AWS access** to inspect the ALB targets and the replicas through Systems Manager.
3. **Environment settings** come from Parameter Store under `/fleetpulse/<env>/env/`.
   Each replica regenerates `/opt/fleetpulse/.env` at every sync.

---

## 2. Build and Push QA Images

Run from the repository root on the `test` branch after merging approved PRs.
Before building, check that the checkout is clean and points to the reviewed commit on `origin/test`.

```bash
set -e
git fetch origin test
test "$(git branch --show-current)" = test
test "$(git rev-parse HEAD)" = "$(git rev-parse origin/test)"
test -z "$(git status --porcelain)"

SHA=$(git rev-parse HEAD)

publish() {  # publish <repository> <service> <Dockerfile> [build-args...]
  local repo=$1 svc=$2 dockerfile=$3
  shift 3
  podman build -f "$dockerfile" "$@" -t "docker.io/bnsampedro/$repo:$svc-$SHA" -t "docker.io/bnsampedro/$repo:$svc-qa" .
  podman push "docker.io/bnsampedro/$repo:$svc-$SHA"
  podman push "docker.io/bnsampedro/$repo:$svc-qa"
}
publish fleetpulsefrontend fleet-app apps/web/Dockerfile
publish fleetpulsebackend core-api apps/backend/Dockerfile --build-arg SERVICE=core-api
publish fleetpulsebackend api-gateway apps/backend/Dockerfile --build-arg SERVICE=api-gateway
```

Run the block in a Bash script or subshell so a failed check stops the release.
If the EC2 architecture differs from the build machine, build for the target
architecture with a compatible builder. In Docker Hub, record the three QA tags
and their digests before connecting to EC2.

---

## 3. Deploy to QA

QA updates itself ([FTW-132](../specs/FTW-132.md)). Cloudflare sends `grupo1qa.programacionwebuce.net` to
`fleetpulse-alb`, which forwards it to the EC2 `fleetpulse-qa-replica`. A merge to `test` runs
`deploy.yml`, which publishes the `<service>-qa` images; every 5 minutes the replica's
`fleetpulse-sync` timer pulls `test` and those images and runs `docker compose up -d`. The image
names and other settings come from SSM (`/fleetpulse/qa/env/`), not from a file on the server.

To deploy: merge the `dev` → `test` pull request, wait for the Deploy run to succeed, and check
that the target group `fleetpulse-qa-app` stays healthy. Then run step 4. If the Deploy run
failed, publish the images by hand (step 2); the replica picks them up on its next sync.

---

## 4. Validate Deployment

Replace `<host>` with the QA (or PROD) hostname:

1. **Ingress health:**
   ```bash
   curl -fsS https://<host>/healthz
   ```
   Expected: `ok` (HTTP 200).
2. **Fleet SPA:**
   ```bash
   curl -fsSI https://<host>/app/
   ```
   Expected: HTTP 200 with `Cache-Control: no-store`.
3. **Runtime config:**
   ```bash
   curl -fsS https://<host>/app/config.json
   ```
   Expected: JSON containing `apiBaseUrl`, `keycloakUrl`, `keycloakRealm`, and `keycloakClientId`.
4. **API Gateway auth enforcement:**
   ```bash
   curl -i https://<host>/api/v1/vehicles
   ```
   Expected: HTTP `401 Unauthorized` without a bearer token.
5. **Login round trip:**
   Open `https://<host>/app/` in a browser, sign in via Keycloak, and verify you are redirected back to `/app/callback` and authenticated. Confirm that Fleet displays the demo vehicles after login.

---

## 5. Promote QA to PROD

1. Validate QA with step 4 and check the CMS container through Session Manager.
   `docker ps --filter name=cms` should show a healthy container after the latest sync.
   Record the digest of each reviewed QA image. If another QA deployment moves a tag
   during review, verify that image again before promotion.
2. Review the QA and PROD Terraform plans against their own state and replica counts.
   Inspect the resource changes, especially the MongoDB instance and volumes.
   Apply the reviewed plans. PROD needs the CMS settings and `COMPOSE_PROFILES=web`
   in SSM. Updating the launch template affects future instances. Check that the
   running PROD replicas have the updated sync script for the Keycloak realm and CMS
   database. Roll out the reviewed template to outdated application replicas before release.
3. After the engineer approves the `test` → `main` PR, merge it and check the Deploy
   workflow. It promotes the QA images to the PROD and release tags on Docker Hub.
   Compare their digests with those recorded in step 1.
4. The sync timer fetches `main` and pulls the PROD images every five minutes.
   Check that the targets in `fleetpulse-prod-app` become healthy, run step 4 of
   this guide against `fleetpulse.systems`, and check the Site24x7 PROD monitors.

---

## 6. Roll Back

For an image rollback, set the affected image references under
`/fleetpulse/<env>/env/` in Parameter Store to the previous verified SHA or release
tags. Each replica picks them up at its next sync. Record the overrides and reconcile
them with Terraform before the next apply. If the release also changed Compose or the
application configuration, revert the corresponding changes through the branch's PR flow.
Repeat the validation in section 4 and record the deployed digests.

### Deployed-Tags Log

Record every QA and PROD deployment here so rollbacks have a verified target tag:

| Date (UTC) | Environment | Service(s) | Tag and digest | Operator | Notes |
| --- | --- | --- | --- | --- | --- |
| _YYYY-MM-DD_ | QA / PROD | `fleet-app`, `core-api`, `api-gateway` | `<service>-<sha>` or `<service>-<VERSION>` / digest | _name_ | _initial deploy / rollback_ |

---

## 7. Keycloak Redirect URI Setup

Keycloak `--import-realm` skips importing if the `fleetpulse` realm already exists in the database.

Add the callback redirect URI once in the Keycloak Admin Console for **QA** and for **PROD**:

1. Open the Keycloak Admin Console for the target environment.
2. Select realm **`fleetpulse`** -> **Clients** -> **`fleetpulse-web`**.
3. Under **Valid redirect URIs**, add:
   ```text
   https://<host>/app/callback
   ```
4. Save the client configuration.

---

## 8. Local Full-Stack Run

Follow [Run locally](../../README.md#run-locally) in the root README: one Compose stack with the
API gateway on `8000`, Keycloak on `8080`, and the fleet app on `http://localhost:5173/app/`.
