# ADR-015: API gateway

- **Status:** Proposed (superseded by [ADR-033](ADR-033-amazon-api-gateway.md) when accepted — see ADR-033)
- **Date:** 2026-11-27

## Context
Clients (fleet app, customer app, external integrations) need a single HTTP entry point in front of `core-api` and `assistant` to handle cross-cutting concerns consistently.

## Options
1. **Direct client calls** to each backend service, duplicating CORS, rate limiting, and JWT validation in every service.
2. **Spring Cloud Gateway** (`backend/api-gateway`) in front of `core-api` and `assistant` for JWT checks, rate limits, CORS, and routing.

## Decision
Use Spring Cloud Gateway in front of `core-api` and `assistant` to centralize JWT validation, rate limiting, CORS, and request routing.

## Consequences
- **Good:** Single HTTP edge for backend APIs, consistent security/rate-limit enforcement, and native fit with the Spring Boot stack.
- **Bad:** **Still Proposed**; adds one more Spring Boot container/hop in latency and deployment, and must be kept in sync with route changes.
