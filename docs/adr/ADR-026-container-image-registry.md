# ADR-026: Container image registry — Docker Hub vs GHCR

- **Status:** Proposed
- **Date:** 2026-12-01
- **Jira:** FTW-47, FTW-9

## Context
Course requirement #9 (`1.3`) and Confluence `6.1` specify Docker Hub as the container image registry, whereas `FTW-47` specifies GitHub Container Registry (GHCR).

## Options
1. Publish container images to Docker Hub.
2. Publish container images to GitHub Container Registry (GHCR).

## Decision
Option 1 (Proposed): use Docker Hub to satisfy course requirement `1.3` #9 and `6.1`, and update `FTW-47`.

## Consequences
- **Good:** Matches course rubric #9 and existing `6.1` / `6.2` deployment documentation (and aligns with ADR-022).
- **Bad:** Still Proposed (pending team approval); subject to Docker Hub free-tier rate limits and requires keeping `FTW-47` updated.
