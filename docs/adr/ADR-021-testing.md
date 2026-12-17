# ADR-021: Testing

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
The team needs automated verification across Java services, React frontends, end-to-end user flows, and GPS/API load before merging to `dev`, `test`, and `main`.

## Options
1. **Manual testing** plus basic unit tests only.
2. **Full automated pyramid in GitHub Actions:** JUnit 5 and Testcontainers in the backend, Vitest in the frontend, Playwright for E2E, and k6 for load.

## Decision
Use JUnit 5 and Testcontainers in the backend, Vitest in the frontend, Playwright for E2E, and k6 for load testing, all running in GitHub Actions.

## Consequences
- **Good:** High confidence against regressions with real database containers in Testcontainers and automated E2E/load checks.
- **Bad:** Longer CI runtimes and maintenance effort to keep Playwright/k6 scripts updated as features evolve.
