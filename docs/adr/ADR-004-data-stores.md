# ADR-004: Data stores (four independent databases, one for each kind of data)

- **Status:** Accepted (extended by ADR-025)
- **Date:** 2026-11-27

## Context
Business data must stay correct and connected; GPS positions arrive every few seconds per vehicle and grow fast; the live map needs the current state instantly; and remote engine/door commands require an append-only, tamper-evident audit log (and course requirement 1.3 #11 asks for four independent databases). The prototype keeps everything in PostgreSQL.

## Options
1. PostgreSQL only.
2. Four independent databases: PostgreSQL 16 (+ pgvector extension) for business data and RAG embeddings, MongoDB for position history, Redis for live state and rate-limit counters, and Amazon DynamoDB for the immutable command audit log (extended by ADR-025).

## Decision
Option 2: four independent databases — PostgreSQL 16 (+ pgvector), MongoDB (document), Redis (cache), and Amazon DynamoDB (immutable command audit, extended by ADR-025; see Confluence 5.1, 5.2, 5.3, and 5.4).

## Consequences
- **Good:** Each store fits its data, position history expires with a TTL index (7/30/90 days by plan), the live map updates instantly, command audits are append-only in DynamoDB with PITR, and the four independent engines satisfy course requirement 1.3 #11.
- **Bad:** There are more data stores and containers to run, back up, and protect (FTW-40, FTW-98), existing positions must be migrated (FTW-59), and the four stores must be kept consistent across operational state and audit history.
