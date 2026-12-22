# ADR-032: PostgreSQL transactional outbox for n8n events

- **Status:** Proposed
- **Date:** 2026-12-21
- **Jira:** FTW-68

## Context

Core API must reliably deliver domain events to n8n, including when a webhook or API replica is
temporarily unavailable. The business change and its event must commit together.

## Options

1. **PostgreSQL outbox table:** store event rows in the business transaction and publish them from
   a scheduled worker.
2. **Redis Streams:** append events to a stream and consume them separately from the PostgreSQL
   transaction.

## Decision

Use the PostgreSQL outbox table. It needs no additional service, and an event is committed or
rolled back with the account or alert change. A worker claims rows with `FOR UPDATE SKIP LOCKED`
and posts them to n8n.

## Consequences

- Events survive API and webhook outages and are retried with backoff.
- Delivery is at least once. If n8n accepts a request before the database marks it sent, a repeated
  event is possible; the consumer uses `id` to deduplicate it.
- PostgreSQL retains unsent events; sent rows are removed after 30 days.
- Redis Streams would separate delivery from PostgreSQL, but would need coordination to make the
  database write and stream append atomic.
