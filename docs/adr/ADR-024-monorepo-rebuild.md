# ADR-024: Rebuild on the new monorepo vs extend the prototype

- **Status:** Proposed
- **Date:** 2026-12-01
- **Jira:** FTW-32, FTW-40, FTW-43, FTW-46

## Context
`FTW-32` created a new Turborepo + Gradle multi-project monorepo on `origin/dev` (`backend/core-api`, `backend/gps-gateway`, `backend/api-gateway`, `backend/assistant`, `apps/fleet`, `apps/customer`, `apps/landing`), whereas `FTW-40`, `FTW-43`, and `FTW-46` still reference deploying or extending the standalone prototype.

## Options
1. Rebuild cleanly on the `origin/dev` monorepo, reusing prototype logic selectively.
2. Deploy and extend the standalone prototype repository.

## Decision
Option 1 (Proposed): use the `origin/dev` monorepo as the single codebase and rewrite `FTW-40`, `FTW-43`, and `FTW-46` to target it.

## Consequences
- **Good:** Eliminates Sprint 2 rework and aligns all services with Confluence `4.2`, `5.1`, `6.1`, and `6.2`.
- **Bad:** Still Proposed (pending team approval); requires updating the Sprint 2 Jira tasks that still point to the prototype.
