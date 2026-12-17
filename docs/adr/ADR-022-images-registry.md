# ADR-022: Images registry

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
CI/CD pipelines need a container registry to store built Docker images for backend services and frontends before deploying to AWS ECS.

## Options
1. **Docker Hub.**
2. **GitHub Container Registry (GHCR)** or **AWS ECR**.

## Decision
Use Docker Hub as the container image registry.

## Consequences
- **Good:** Simple setup, familiar to the whole team, and works directly with GitHub Actions and AWS ECS.
- **Bad:** Public/private repository limits and pull rate limits on free Docker Hub tiers compared to AWS ECR inside the same VPC.
