# FTW-47: Images on Docker Hub and manual deployment runbook for QA and PROD

| Field | Value |
| --- | --- |
| Jira | [FTW-47](https://brunosapedro123.atlassian.net/browse/FTW-47) |
| Owner | Esteban Narváez (DevOps/SRE) |
| Sprint | Sprint 2 |
| Spec status | Approved |
| Course requirement | #9 Docker and Docker Hub |
| Product requirement | none |
| Branch | `feature/FTW-47-docker-hub` |

## 1. Context

The professor accepted a manual deployment for Sprint 2:

1. test locally
2. merge to `test`
3. `docker build`
4. `docker push`
5. SSH to the EC2
6. `docker pull`
7. start the containers
8. validate

`backend/core-api/Dockerfile` and `backend/api-gateway/Dockerfile` already exist.
`apps/fleet` has no image yet. `infra/compose.qa.yaml` and `infra/compose.prod.yaml` already
declare a `fleet-app` service (`FLEET_APP_IMAGE`, port 4173, `PUBLIC_API_URL`,
`PUBLIC_KEYCLOAK_URL`).

## 2. Requirement

- **In scope:**
  - a multi-stage fleet-app image with a non-root user, configured at runtime
  - tags `qa-<sha>` and `prod-<sha>`; PROD reuses the image that passed QA (re-tag, no rebuild)
  - a runbook
  - the fleet route in Caddy
  - fixes for the infra name mismatches that block the deploy
- **Out of scope:**
  - images for `gps-gateway`, `assistant`, `customer` and `landing`
  - a Trivy scan
  - CI builds of the fleet image (Sprint 3)

## 3. Contract

### Decision: one image configured at runtime

There is no `VITE_*` value baked in for QA or PROD. The image serves `/app/config.json` from
environment variables.

### Shared runtime config contract (FTW-46 reads it, FTW-47 serves it)

The app fetches `${import.meta.env.BASE_URL}config.json` (that is `/app/config.json`) with
`cache: "no-store"` before the first render. The file is optional:

```json
{ "apiBaseUrl": "https://qa.<domain>/api", "keycloakUrl": "https://qa.<domain>/auth",
  "keycloakRealm": "fleetpulse", "keycloakClientId": "fleetpulse-web" }
```

Each field is resolved in this order of precedence:

1. A valid value in `config.json`.
2. A `VITE_*` value.
3. A same-origin default.

The app is built with Vite `base: "/app/"` (FTW-46).

### Files

- `apps/fleet/Dockerfile`, built with the repository root as the build context:
  - **Stage `build`:** `node:24-alpine` (pinned tag) with `corepack enable`. It copies:
    - `pnpm-lock.yaml`, `pnpm-workspace.yaml`, the root `package.json` and `turbo.json`
    - `packages/ui` and `apps/fleet`

    Then it runs `pnpm install --frozen-lockfile --filter @fleetpulse/fleet...` and
    `pnpm turbo run build --filter=@fleetpulse/fleet`.
  - **Stage `runtime`:** `nginxinc/nginx-unprivileged:<pinned>-alpine`, which runs as non-root
    (uid 101). `dist` is copied to `/usr/share/nginx/html/app/`. Image `ENV` defaults:
    `PUBLIC_KEYCLOAK_REALM=fleetpulse` and `PUBLIC_KEYCLOAK_CLIENT_ID=fleetpulse-web`.
- `apps/fleet/nginx/default.conf.template`, rendered by the image's envsubst entrypoint:
  - `listen 4173`
  - `location = /app/config.json` returns the JSON built from `PUBLIC_API_URL`,
    `PUBLIC_KEYCLOAK_URL`, `PUBLIC_KEYCLOAK_REALM` and `PUBLIC_KEYCLOAK_CLIENT_ID`, with
    `Cache-Control: no-store`. It writes nothing to disk.
  - `location /app/` uses `try_files $uri /app/index.html`. `index.html` is not cached.
  - `/app/assets/` is immutable for one year.
- `apps/fleet/Dockerfile.dockerignore`: the root `.dockerignore` excludes `apps/` and
  `packages/`, so this per-Dockerfile ignore file (picked up by BuildKit) is needed.
  - It keeps `apps/fleet`, `packages` and the root workspace files.
  - It excludes `node_modules`, `.turbo`, `dist`, `backend`, `spikes`, `docs`, `.git` and `.env*`.
  - The root `.dockerignore` is left untouched.
- `infra/Caddyfile`:
  - Add `handle /app/* { reverse_proxy {$FLEET_APP_UPSTREAM} }` before the fallback.
  - Fix the fallback to `{$LANDING_UPSTREAM}`. Compose never sets `ASTRO_UPSTREAM`.
  - Translate the Spanish comments you touch.
  - The `FLEET_APP_UPSTREAM` variable is added to the caddy service in both compose files.
- `infra/compose.qa.yaml` and `infra/compose.prod.yaml`, service `fleet-app`:
  - optional `PUBLIC_KEYCLOAK_REALM` and `PUBLIC_KEYCLOAK_CLIENT_ID`
  - `read_only: true`
  - `tmpfs: [/tmp, /var/cache/nginx]` and any other path nginx-unprivileged writes to
  - healthcheck `wget -qO- http://127.0.0.1:4173/app/config.json`
  - memory limit
- `infra/compose.qa.yaml` and `infra/compose.prod.yaml`, service `api-gateway`: the compose
  files pass `CORE_API_UPSTREAM` and `ASSISTANT_UPSTREAM`, but the gateway reads `CORE_API_URI`
  and `ASSISTANT_URI` (check `backend/api-gateway/src/main/resources/application.yml`).
  - Rename the variables in compose to match.
  - Fix the assistant port to the one the assistant really listens on.
- `docs/devops/manual-deploy.md` (runbook) gives exact commands for:
  1. Prerequisites: `docker login` with an access token (never committed), SSH key,
     `~/fleetpulse/.env` on the host.
  2. Build and push, for the fleet app and for the backend services:

     ```bash
     docker buildx build -f apps/fleet/Dockerfile -t $DOCKERHUB_USER/fleetpulse-fleet-app:qa-$(git rev-parse --short HEAD) --push .
     ```

     The same pattern applies to `backend/core-api/Dockerfile` and `backend/api-gateway/Dockerfile`.
  3. Deploy to QA: `ssh`, then `git pull`. Set `*_IMAGE=...:qa-<sha>` in `.env`. Then run
     `docker compose --env-file .env -f infra/compose.qa.yaml pull` and `up -d`.
  4. Validate: `/healthz`, `/app/`, `/app/config.json`, `/api/v1/vehicles` (401 without a token)
     and the login round trip.
  5. Promote: `docker buildx imagetools create -t <user>/<image>:prod-<sha> <user>/<image>:qa-<sha>`
     (same digest). Then repeat the deploy steps on PROD.
  6. Roll back: set the previous `prod-<sha>` and run `up -d`. Keep a deployed-tags log table.
  7. Keycloak: `--import-realm` skips an existing realm. Add `https://<host>/app/callback` to
     `fleetpulse-web` once in the admin console of QA and of PROD.
  8. Local run so every member can start front and back.
- `docs/devops/ci-cd.md`: link the runbook and explain the tag scheme. CI uses `<sha>` and
  `qa`/`prod`; the manual flow uses `qa-<sha>` and `prod-<sha>`.

## 4. Acceptance criteria

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The repo root | `docker build -f apps/fleet/Dockerfile -t fleet:test .` | The build succeeds |
| 2 | `docker run -e PUBLIC_API_URL=https://x/api -p 4173:4173 fleet:test` | `curl localhost:4173/app/config.json` | The JSON contains the injected values |
| 3 | The running container | `docker exec <c> id` | Not uid 0 |
| 4 | The running container | `curl localhost:4173/app/some/route` | `index.html` (SPA fallback) |
| 5 | A QA image `qa-<sha>` | Promote | `prod-<sha>` has the same digest |
| 6 | The QA compose | `docker compose -f infra/compose.qa.yaml config` (with a dummy `.env`) | Valid |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Manual | Criteria 1 to 6 | Docker | Local, then QA and PROD |

## 6. Observability (ODD)

- Container healthcheck on `/app/config.json`.
- nginx access logs go to stdout.
- The runbook keeps the deployed-tags log table.

## 7. QA and production impact

- **Configuration per environment:** `FLEET_APP_IMAGE`, `PUBLIC_*` and `FLEET_APP_UPSTREAM` in
  the host `.env` and in compose. There are no credentials in the repo.
- **Rollback:** run with the previous tag (runbook step 6).

## 8. Risks and open points

- `deploy.yml` only discovers `backend/*/Dockerfile`, so the fleet image is still manual.
- Docker Hub account name: use the variable `DOCKERHUB_USER`.

## 9. Links

- Jira: FTW-47 · Depends on FTW-43, FTW-46 · Next: FTW-40, FTW-52
