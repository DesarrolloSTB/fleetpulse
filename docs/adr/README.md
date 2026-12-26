# Architecture Decision Records (ADRs)

This directory contains the Architecture Decision Records for **FleetPulse**, migrated from Confluence page **"9. Decisions (ADR)"**.

## Index

| ADR | Title | Status | Link |
| --- | --- | --- | --- |
| ADR-001 | Frontend framework | Accepted | [ADR-001-frontend-framework.md](ADR-001-frontend-framework.md) |
| ADR-002 | Backend framework | Accepted | [ADR-002-backend-framework.md](ADR-002-backend-framework.md) |
| ADR-003 | Identity | Accepted | [ADR-003-identity.md](ADR-003-identity.md) |
| ADR-004 | Data stores | Accepted (extended by ADR-025) | [ADR-004-data-stores.md](ADR-004-data-stores.md) |
| ADR-005 | Communication methods | Accepted | [ADR-005-communication-methods.md](ADR-005-communication-methods.md) |
| ADR-006 | Landing page | Accepted (Strapi 5, FTW-58) | [ADR-006-landing-page.md](ADR-006-landing-page.md) |
| ADR-007 | Payments | Accepted; provider chosen in Sprint 4 | [ADR-007-payments.md](ADR-007-payments.md) |
| ADR-008 | Notifications | Accepted | [ADR-008-notifications.md](ADR-008-notifications.md) |
| ADR-009 | AI | Accepted | [ADR-009-ai.md](ADR-009-ai.md) |
| ADR-010 | Cloud | Accepted | [ADR-010-cloud.md](ADR-010-cloud.md) |
| ADR-011 | Medallion architecture for telemetry | Optional, decided in Sprint 3 | [ADR-011-medallion-architecture.md](ADR-011-medallion-architecture.md) |
| ADR-012 | Who can command a vehicle | Accepted | [ADR-012-vehicle-commands.md](ADR-012-vehicle-commands.md) |
| ADR-013 | Route calculation | Accepted | [ADR-013-route-calculation.md](ADR-013-route-calculation.md) |
| ADR-014 | Microfrontends | Proposed | [ADR-014-microfrontends.md](ADR-014-microfrontends.md) |
| ADR-015 | API gateway | Proposed | [ADR-015-api-gateway.md](ADR-015-api-gateway.md) |
| ADR-016 | Architectures | Accepted | [ADR-016-architectures.md](ADR-016-architectures.md) |
| ADR-017 | Edge security | Proposed | [ADR-017-edge-security.md](ADR-017-edge-security.md) |
| ADR-018 | Monitoring and alerting | Proposed | [ADR-018-monitoring-and-alerting.md](ADR-018-monitoring-and-alerting.md) |
| ADR-019 | High availability | Proposed | [ADR-019-high-availability.md](ADR-019-high-availability.md) |
| ADR-020 | WebAssembly | Proposed; checked in a spike | [ADR-020-webassembly.md](ADR-020-webassembly.md) |
| ADR-021 | Testing | Accepted | [ADR-021-testing.md](ADR-021-testing.md) |
| ADR-022 | Images registry | Accepted | [ADR-022-images-registry.md](ADR-022-images-registry.md) |
| ADR-023 | Desktop and Android packaging | Accepted | [ADR-023-tauri-packaging.md](ADR-023-tauri-packaging.md) |
| ADR-024 | Rebuild on the new monorepo vs extend the prototype | Proposed | [ADR-024-monorepo-rebuild.md](ADR-024-monorepo-rebuild.md) |
| ADR-025 | Fourth database (DynamoDB) vs immutable PostgreSQL for command audit | Accepted | [ADR-025-dynamodb-command-audit.md](ADR-025-dynamodb-command-audit.md) |
| ADR-026 | Container image registry — Docker Hub vs GHCR | Proposed | [ADR-026-container-image-registry.md](ADR-026-container-image-registry.md) |
| ADR-027 | Microfrontends — React-only independent builds vs Module Federation + Vue 3 | Accepted | [ADR-027-microfrontends-strategy.md](ADR-027-microfrontends-strategy.md) |
| ADR-028 | gRPC for GPS ingestion — optional vs discarded | Proposed | [ADR-028-grpc-gps-ingestion.md](ADR-028-grpc-gps-ingestion.md) |
| ADR-029 | Design principles and where they are applied | Proposed | [ADR-029-design-principles.md](ADR-029-design-principles.md) |
| ADR-030 | Repository layout (frontend, backend, contracts, infra, tests, docs) | Superseded by ADR-031 | [ADR-030-repository-layout.md](ADR-030-repository-layout.md) |
| ADR-031 | Repository layout of the refactor (apps, packages, infra, docs) | Accepted | [ADR-031-repository-layout-refactor.md](ADR-031-repository-layout-refactor.md) |
| ADR-033 | Amazon API Gateway HTTP API in place of Spring Cloud Gateway | Proposed | [ADR-033-amazon-api-gateway.md](ADR-033-amazon-api-gateway.md) |

## ADR Template

```markdown
# ADR-XXX: Title

- **Status:** Proposed | Accepted | Deprecated | Superseded
- **Date:** YYYY-MM-DD

## Context
What problem or requirement motivates this decision?

## Options
1. Option A
2. Option B

## Decision
What was chosen and why.

## Consequences
- **Good:** Positive effects.
- **Bad:** Trade-offs, risks, or open items.
```
