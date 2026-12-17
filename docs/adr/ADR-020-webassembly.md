# ADR-020: WebAssembly

- **Status:** Proposed; checked in a spike
- **Date:** 2026-11-27

## Context
The fleet app needs to compute route adherence (distance from current GPS point to the planned route) and remaining route distance smoothly in the browser without round-trips to the backend.

## Options
1. **Pure TypeScript/JavaScript** geospatial calculations in the browser or **backend-only** calculation.
2. **A small Rust module compiled to WebAssembly** (`apps/wasm`) that calculates distance to the planned route and remaining distance in the fleet app.

## Decision
Build a small Rust-to-WebAssembly module (`apps/wasm`) for route math in the fleet app, to be validated in a technical spike.

## Consequences
- **Good:** Fast, deterministic client-side geospatial math and fulfills/showcases WebAssembly in the frontend stack.
- **Bad:** **Still Proposed (pending spike verification)**; introduces Rust/wasm-pack tooling into the build pipeline for a 3-person team.
