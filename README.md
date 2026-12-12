# FleetPulse

FleetPulse monorepo — a fleet-management web app backed by a Spring Boot service, with a
shared OpenAPI contract.

## Prerequisites

- Node 22 (see `.nvmrc`)
- pnpm 11
- JDK 21 (Gradle is provided through the wrapper, no separate Gradle install needed)

## Commands

```bash
pnpm install        # install all workspace dependencies
pnpm dev            # start the web dev server (http://localhost:5173)
pnpm build          # build every workspace
pnpm test           # run backend and web tests
```

`pnpm dev` proxies `/actuator` and `/api` to the api-gateway on `http://localhost:8000`, so
start the stack first (`docker compose -f infra/compose.yaml up -d`) if you want the health
check to show `UP`.

## Repo layout

- `apps/web` — React 19 + Vite 6 frontend, typed API client from the contract
- `apps/e2e` — end-to-end tests (placeholder)
- `packages/ui` — shared UI primitives (`status-badge`, …)
- `packages/api-contract` — OpenAPI contract (`openapi.yaml`) + generated TS types
- `packages/eslint-config` — shared ESLint config
- `packages/typescript-config` — shared TypeScript config
- `apps/backend` — Gradle / Spring Boot 4 services (`services/core-api`, `libs/web-security`)
- `specs` — empty spec placeholders, filled in as endpoints are added
- Full layout rationale: [docs/adr/ADR-030-repository-layout.md](docs/adr/ADR-030-repository-layout.md)

## Why `api-contract` stays on TypeScript 5.9

`openapi-typescript` generates the contract types using TypeScript's JavaScript API, which
TypeScript 7 dropped. `packages/api-contract` therefore pins TypeScript `^5.9`. The rest of
the repo uses TypeScript 7; there is no cross-package type dependency on `api-contract`'s
TS version beyond the generated `paths`/`components` types.
