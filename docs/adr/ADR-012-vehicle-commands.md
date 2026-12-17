# ADR-012: Who can command a vehicle

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
Remote vehicle commands (locking/unlocking doors, stopping the engine) carry safety and liability risks, so permissions must be strictly enforced by user role and driver capability.

## Options
1. **Binary admin/user model** where any logged-in operator can send all commands.
2. **Three-role authorization model** (`ACCOUNT_ADMIN`, `VEHICLE_OWNER`, `DRIVER`) with explicit engine-stop approval rules.

## Decision
Enforce three roles: `ACCOUNT_ADMIN` for every vehicle; `VEHICLE_OWNER` for their own vehicles; `DRIVER` for doors, and for the engine only when granted `"Can stop the engine directly"`. Otherwise, the driver requests the stop and the admin or owner approves it.

## Consequences
- **Good:** Clear safety guardrails against unauthorized engine stops and direct mapping to Keycloak roles and domain rules.
- **Bad:** Requires an approval workflow (request + notification + confirmation) and careful permission checks on every command endpoint.
