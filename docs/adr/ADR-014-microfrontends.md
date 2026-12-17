# ADR-014: Microfrontends

- **Status:** Proposed
- **Date:** 2026-11-27

## Context
FleetPulse has three distinct user-facing web surfaces with different audiences and rendering needs: a public marketing site, the authenticated fleet operator app, and the customer tracking portal.

## Options
1. **Single monolithic frontend app** serving landing, fleet dashboard, and customer tracking together.
2. **Three independent frontends** (landing page in Astro, fleet app in React, customer page in React) built and deployed on their own, sharing a small design library (`packages/ui`) from the monorepo.

## Decision
Build and deploy three separate frontends (Astro landing, React fleet app, React customer page) sharing `packages/ui` in the monorepo.

## Consequences
- **Good:** Independent deployments, optimal rendering per surface (SSG for landing, CSR + Tauri for fleet), and consistent UI via `packages/ui`.
- **Bad:** **Still Proposed**; requires managing three build/deploy pipelines and keeping shared UI package versions aligned across apps.
