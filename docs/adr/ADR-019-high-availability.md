# ADR-019: High availability

- **Status:** Proposed
- **Date:** 2026-11-27

## Context
Fleet tracking and remote vehicle commands cannot go down during a single container restart or availability-zone issue in production (`main`).

## Options
1. **Single instance per service** and single-AZ databases to minimize cost.
2. **Load balancers with two instances of each service** (ECS Fargate tasks) and **managed databases with a replica** (RDS Multi-AZ, MongoDB Atlas, ElastiCache).

## Decision
Run load balancers (ALB/NLB) with two instances of each service and managed databases with a replica.

## Consequences
- **Good:** Zero-downtime deployments and resilience against single-task or AZ failures.
- **Bad:** **Still Proposed**; roughly doubles compute/database AWS costs, so smaller environments (`dev`/`test`) may scale down when not demoing.
