# ADR-005: Communication methods

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
FleetPulse serves different interaction patterns: CRUD/command actions, multi-entity dashboard queries, real-time vehicle map updates, external event integrations (payments, n8n), and internal service-to-service calls.

## Options
1. **REST only** for everything, with polling for live map updates.
2. **Purpose-fit protocols:** REST for actions, GraphQL for dashboard reads, WebSocket for live data, webhooks for events, and gRPC only if needed between services.

## Decision
Use REST for actions, GraphQL for dashboard reads, WebSocket for live data, webhooks for events, and gRPC only if needed between services. This avoids polling overhead on the live map and over-fetching on dashboards while keeping commands simple.

## Consequences
- **Good:** Real-time telemetry updates over WebSocket, flexible dashboard queries via GraphQL, and clean event integration via webhooks.
- **Bad:** More API surface and client/server tooling to document, secure, and test across the 3-person team.
