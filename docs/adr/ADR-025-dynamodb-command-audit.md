# ADR-025: Fourth database (DynamoDB) vs immutable PostgreSQL for command audit

- **Status:** Accepted
- **Date:** 2026-12-01
- **Jira:** FTW-96, FTW-5

## Context
Course requirement 1.3 #11 requires **4 independent databases** (`pgvector` is a PostgreSQL extension and does not count as a separate database engine). In addition, engine and door commands require a tamper-evident, append-only audit log separated from mutable operational state.

## Options
1. Keep an immutable `command_audit_event` table inside PostgreSQL protected by a trigger.
2. Adopt **Amazon DynamoDB** as the 4th independent database for the immutable engine and door command audit log, keeping only operational state (`vehicle_command`, `engine_request`) in PostgreSQL.

## Decision
Option 2: adopt **Amazon DynamoDB** as the 4th independent database for the immutable engine and door command audit log (`FTW-96`), moving `command_audit_event` out of PostgreSQL. PostgreSQL keeps operational state (`vehicle_command`, `engine_request`).

Append-only immutability is enforced by design via conditional `PutItem` with `attribute_not_exists`, IAM policies denying `UpdateItem`, `DeleteItem`, and `BatchWriteItem` deletes, Point-in-Time Recovery (PITR), native Multi-AZ durability, and low On-Demand cost.

## Consequences
- **Good:** Satisfies course requirement 1.3 #11 with four independent databases (PostgreSQL + pgvector, MongoDB, Redis, DynamoDB), provides append-only tamper-evident command auditing with PITR and Multi-AZ out of the box, and keeps operational tables in PostgreSQL focused on current state.
- **Bad:** Operational command state lives in PostgreSQL while audit history lives in DynamoDB (`5.4`); `core-api` adds AWS SDK v2 for DynamoDB; local development runs `amazon/dynamodb-local` in `infra/compose.yaml`.

## Update on 2026-12-21

Engine and door commands will never be built. The existing table and index now store sensitive user, vehicle and share link actions after PostgreSQL commits. FTW-96 defines the event fields and account view.
