# ADR-011: Medallion architecture for telemetry

- **Status:** Optional, decided in Sprint 3
- **Date:** 2026-11-27

## Context
Raw GPS telemetry arrives frequently and may contain noisy coordinates, duplicates, or incomplete fields before being used in analytics, route compliance, or daily AI reports.

## Options
1. **Single raw telemetry store** queried directly by all consumers.
2. **Medallion architecture (Bronze, Silver, Gold layers)** separating raw ingestion, cleaned/validated telemetry, and aggregated metrics.

## Decision
Keep a Medallion architecture (Bronze, Silver, Gold layers) as an optional design to be decided in Sprint 3 based on team capacity and actual query needs.

## Consequences
- **Good:** If adopted, improves data quality and separates raw GPS ingestion from analytics/reporting queries.
- **Bad:** **Still open/optional until Sprint 3**; implementing all three layers adds pipeline complexity and storage/processing overhead for a 3-person team.
