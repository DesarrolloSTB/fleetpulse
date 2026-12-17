# ADR-028: gRPC for GPS ingestion — optional vs discarded

- **Status:** Proposed
- **Date:** 2026-12-01
- **Jira:** FTW-71, FTW-18

## Context
Course requirement `1.3` #14 requires at least 3 communication methods. FleetPulse already uses 4 (REST, GraphQL, WebSocket, and webhooks). `ADR-005` and `11.1` mark gRPC as optional, while `FTW-71` schedules gRPC GPS ingestion.

## Options
1. Discard gRPC and use Redis Pub/Sub + REST/WebSocket.
2. Implement gRPC between `gps-gateway` and `core-api`.

## Decision
Option 1 (Proposed): discard gRPC (keep it optional in `ADR-005`) since 4 communication methods already exceed requirement #14.

## Consequences
- **Good:** Reduces protocol complexity in Sprint 3 and keeps Confluence `4.2` and `5.3` accurate.
- **Bad:** Still Proposed (pending team approval); `FTW-71` must be updated or closed once approved.
