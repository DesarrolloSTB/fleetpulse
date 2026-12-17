# ADR-018: Monitoring and alerting

- **Status:** Proposed
- **Date:** 2026-11-27

## Context
To support Observability-Driven Development (ODD) and quickly detect outages or bugs across backend services and frontend apps, the team needs centralized errors, uptime checks, and logs.

## Options
1. **CloudWatch only** for logs, metrics, and manual error searching.
2. **Best-of-breed observability stack:** **Sentry** for errors in backend and apps, **Site24x7** for uptime, and **CloudWatch** for logs.

## Decision
Use Sentry for error tracking in the backend and apps, Site24x7 for uptime monitoring, and CloudWatch for container/application logs.

## Consequences
- **Good:** Fast stack-trace and frontend error visibility in Sentry, external uptime alerts from Site24x7, and zero-setup container logs in CloudWatch.
- **Bad:** **Still Proposed**; three separate dashboards/accounts to wire up and stay within free-tier quotas.
