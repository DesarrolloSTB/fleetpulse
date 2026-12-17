# ADR-010: Cloud

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
FleetPulse must be deployed to the cloud for QA (`test`) and production (`main`) with multiple backend services, a TCP GPS listener (port 5001), managed databases, and a small student team.

## Options
1. **AWS with containers (ECS Fargate)**, ALB (HTTPS) + NLB (GPS TCP 5001), and managed data services (RDS, MongoDB Atlas, ElastiCache).
2. **Self-managed EC2 VMs** running Docker Compose manually.

## Decision
Deploy on AWS using containers (ECS Fargate with ALB/NLB and managed databases) so the team gets reproducible deployments, TLS termination, and minimal server maintenance.

## Consequences
- **Good:** Clean separation of environments (`dev` / `test` / `main`), managed backups/patching, and native integration with CloudWatch.
- **Bad:** Higher AWS cost than a single VM and steeper IAM/networking setup (VPC, ALB, NLB, ECS task definitions).
