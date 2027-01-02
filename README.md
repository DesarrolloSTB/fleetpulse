# FleetPulse

FleetPulse is a multi-tenant fleet telemetry, route management and AI-assisted logistics platform.
Companies and vehicle owners see their vehicles live on a map, plan trips, receive alerts and SOS,
and share a tracking link with their customers. This monorepo holds the Spring Boot services, the
React and Astro apps, the OpenAPI contract, the local infrastructure and the test suites. The full
documentation is in the Confluence space **FleetPulseWeb**.

## Requirements

| Tool | Version | Check |
| --- | --- | --- |
| Node.js | 22 (`>=22.23.4`, pinned in `.nvmrc`) | `node -v` |
| pnpm | 11 (pinned by `packageManager`; enable it with `corepack enable`) | `pnpm -v` |
| Java | JDK 21 (the wrapper `apps/backend/gradlew` downloads Gradle) | `java -version` |
| Docker Compose v2 or Podman | `docker compose` or `podman compose` | `docker compose version` |

## Layout

| Path | Description |
| --- | --- |
| `apps/backend` | Gradle build: `services/core-api`, `gps-gateway`, `api-gateway`, `assistant` and `libs/web-security` (Java 21, Spring Boot 4) |
| `apps/web` | Fleet app (React 19, Vite; Tauri for desktop and Android) |
| `apps/customer` | Customer tracking page (React, Vite) |
| `apps/landing` | Public landing site (Astro) |
| `apps/cms` | Headless CMS for the landing texts (Strapi) |
| `apps/e2e` | Playwright tests, Postman collection and the GPS simulator |
| `packages/api-contract` | OpenAPI contract and its generated TypeScript types; core-api generates its Java interfaces from it |
| `packages/ui` | Shared UI components (`@fleetpulse/ui`) |
| `packages/eslint-config`, `packages/typescript-config` | Shared lint and TypeScript settings |
| `infra` | Local Compose stack, QA and PROD compose files, Keycloak realm, database schema, Terraform |
| `docs` | ADRs, feature specs, DevOps guides and the [Definition of Done](docs/definition-of-done.md) |

## Run locally

1. Create the local environment file (it only has local placeholders; never commit `infra/.env`):
   ```bash
   cp infra/.env.example infra/.env
   ```
2. Start the stack. The first run builds the four backend images, so it takes a few minutes:
   ```bash
   docker compose -f infra/compose.yaml up -d --build
   ```
   With Podman use `podman compose` here and below.
3. Create a user: open the [Keycloak admin console](http://localhost:8080/admin/) (user `admin`,
   password from `KEYCLOAK_ADMIN_PASSWORD`), select the realm `fleetpulse`, add an enabled user
   with an email and a permanent password (8 characters with upper case, lower case and a number),
   assign it the realm role `ACCOUNT_ADMIN`, and copy its **ID** (the token `sub`).
4. Load the demo vehicles for that user (add `CONTAINER_ENGINE=podman` with Podman):
   ```bash
   bash infra/db/demo/seed-vehicles.sh <user-id>
   ```
5. Start the fleet app. Turborepo builds `@fleetpulse/ui` and the contract types first:
   ```bash
   pnpm install
   cp apps/web/.env.example apps/web/.env.local
   pnpm turbo run dev --filter @fleetpulse/web
   ```
6. Open http://localhost:5173/app/ and sign in. The list shows `DEMO-001` online (for 90 seconds
   after the seed; run it again to refresh), `DEMO-002` offline and `DEMO-003` without a position.

Stop with `docker compose -f infra/compose.yaml down` (add `-v` to delete the local data). The
other apps have their own guides: [landing](apps/landing/README.md), [cms](apps/cms/README.md),
[desktop and Android](apps/web/README.md).

### Local ports

| Port | Service |
| --- | --- |
| 5173 | Fleet app (Vite, under `/app/`) |
| 5174 | Customer page (Vite) |
| 4321 | Landing (Astro) |
| 1337 | CMS (Strapi) |
| 8000 | API gateway: the only entry to the backend (`/api/**`, `/ws/**`, `/api/osmand`) |
| 8001 | DynamoDB Local (`127.0.0.1` only) |
| 8080 | Keycloak |
| 4566 | Floci local Amazon API Gateway HTTP API, optional (`127.0.0.1` only) |
| 5432, 27017, 6379 | PostgreSQL, MongoDB, Redis |

core-api (8081), gps-gateway (8082) and assistant run only inside the Compose network.

### Local Amazon API Gateway (Floci)

To test the HTTP API Gateway routing and JWT authorizer locally with Floci (`FTW-299`):

```bash
docker compose -f infra/compose.yaml -f infra/compose.floci.yaml up -d --build
bash infra/floci/check-api.sh
```

`check-api.sh` reads `KEYCLOAK_SCHEDULER_SECRET` from your shell or
`infra/.env` and verifies routing, JWT validation, Authorization Code + PKCE login, CORS preflights,
and that `/ws` stays on the Spring gateway on port `8000` (HTTP APIs do not carry WebSocket).

What Floci does **not** prove: private network and VPC Link isolation, IAM permissions and
resource policies, API Gateway throttling and quotas, and custom domains, TLS or Cloudflare routing.

## Tests

```bash
pnpm turbo run build lint check-types test --filter @fleetpulse/web   # one app
cd apps/backend && ./gradlew :services:core-api:test                   # one service
```

The backend integration tests use Testcontainers and need Docker or Podman running. The test
levels are in Confluence *8.1 QA test plan*.

## Contributing

- Branch from `dev` with the Jira key: `feature/FTW-<n>-<short-name>` (or `fix/`, `docs/`, ...).
- Conventional Commits with the key in the scope: `feat(FTW-42): add telemetry endpoint`. The
  **Commit messages** check rejects a commit without `FTW-<n>`.
- Open the PR to `dev` with the template; it merges with one approval and green CI. `test` (QA)
  and `main` (PROD) only receive PRs from `dev` and `test`.
- Every PR meets the [Definition of Done](docs/definition-of-done.md).

## Why `api-contract` stays on TypeScript 5.9

`openapi-typescript` generates the contract types with TypeScript's JavaScript API, which
TypeScript 7 dropped, so `packages/api-contract` pins TypeScript `^5.9`. The rest of the repo uses
TypeScript 7.

## Documentation

- Architecture decisions: [docs/adr](docs/adr/README.md)
- Repository layout: [ADR-030](docs/adr/ADR-030-repository-layout.md)
- Delivery and deploy: [docs/devops](docs/devops)
- Confluence space **FleetPulseWeb**
