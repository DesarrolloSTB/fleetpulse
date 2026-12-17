# ADR-013: Route calculation

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
FleetPulse manages commercial/delivery vehicles that need realistic road routes and ETAs, while remaining resilient if a routing engine is unavailable or lacks truck data.

## Options
1. **Paid external routing API only** (e.g., Google Maps Directions).
2. **Self-hosted/open routing fallback chain:** Truck route (**Valhalla**), car route (**OSRM**) as fallback, straight line as last option.

## Decision
Use truck routing via Valhalla as primary, OSRM car routing as fallback, and straight-line distance as the last-resort fallback.

## Consequences
- **Good:** No per-request third-party routing billing, truck-aware routing when available, and graceful degradation instead of hard failures.
- **Bad:** Valhalla and OSRM require map data/containers to host or external endpoints, and fallback routes (OSRM or straight line) are less accurate for heavy trucks.
