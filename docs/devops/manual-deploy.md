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
2. **SSH access** to the QA and PROD EC2 instances (`ssh -i ~/.ssh/<key>.pem ec2-user@<host>`).
3. **Host environment file** at `~/fleetpulse/infra/.env` on each EC2 instance (created from `infra/.env.example` with real environment values, `chmod 600 ~/fleetpulse/infra/.env`).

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

QA updates itself ([FTW-132](../specs/FTW-132.md)). Cloudflare sends `qa.fleetpulse.systems` to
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

## 5. Promote QA to PROD (Re-tag, No Rebuild)

A merge to `main` does this through `deploy.yml`. By hand, once QA validation passes,
re-tag each QA image without rebuilding, so PROD gets the same digest. Bump `VERSION`
first: a release tag is never overwritten.

```bash
VERSION=$(cat VERSION)
for image in fleetpulsefrontend:fleet-app fleetpulsebackend:core-api fleetpulsebackend:api-gateway; do
  docker buildx imagetools create -t "docker.io/bnsampedro/$image-prod" \
    -t "docker.io/bnsampedro/$image-$VERSION" "docker.io/bnsampedro/$image-qa"
done
```

Connect to the PROD host, use the reviewed Compose configuration for the release, and
update its `.env` with the `<service>-<VERSION>` tags.
Run the equivalent pull, up and ps commands with `infra/compose.prod.yaml`.
Run step 4 against the PROD hostname and record the tags and digests.

---

## 6. Roll Back

In QA, revert the merge on `test`, or set the previous `<service>-<sha>` tag in SSM; the replica applies it on its next sync. In PROD, set the previous `<service>-<VERSION>` tags in `~/fleetpulse/infra/.env`, then pull and recreate the affected services:

```bash
docker compose --env-file infra/.env -f infra/compose.prod.yaml pull fleet-app core-api api-gateway
docker compose --env-file infra/.env -f infra/compose.prod.yaml up -d fleet-app core-api api-gateway
```

Repeat the validation in step 4 against the affected hostname.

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
