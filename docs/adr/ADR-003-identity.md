# ADR-003: Identity

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
FleetPulse is a multi-tenant SaaS with role-based access control (`ACCOUNT_ADMIN`, `VEHICLE_OWNER`, `DRIVER`) across a web app, desktop/Android Tauri apps, and multiple Spring Boot services.

## Options
1. **Keycloak (Keycloak 26):** Self-hosted OIDC/OAuth2 identity provider with realms, roles, JWTs, and user management out of the box.
2. **Custom login service:** Build and maintain our own authentication, password hashing, token issuance, and refresh endpoints in `core-api`.

## Decision
Use Keycloak instead of building our own login. Spring Boot services act as OAuth2 Resource Servers validating Keycloak JWTs, reducing security risk for a 3-person team.

## Consequences
- **Good:** Standard OIDC/OAuth2 flows, built-in role management (`ACCOUNT_ADMIN`, `VEHICLE_OWNER`, `DRIVER`), and no custom password/token security code to maintain.
- **Bad:** One extra stateful container to run locally and deploy/back up in AWS, plus initial realm and client configuration overhead.
