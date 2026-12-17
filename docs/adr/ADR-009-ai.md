# ADR-009: AI

- **Status:** Accepted
- **Date:** 2026-11-27

## Context
Business-plan users need an AI assistant for fleet questions and daily reports that answers using FleetPulse domain knowledge and live authorized fleet data without leaking cross-tenant information.

## Options
1. **Direct LLM calls without RAG or tool authorization**, stuffing static prompts.
2. **LLM with RAG over `pgvector`** for the assistant and daily report, plus **MCP tools** at runtime for authorized, read-only Business fleet queries (email tool optional).

## Decision
Use an LLM with RAG over `pgvector` for the assistant and daily report, requiring MCP tools at runtime for authorized, read-only Business fleet queries (with an optional email tool).

## Consequences
- **Good:** Reuses PostgreSQL (`pgvector`) instead of adding a separate vector DB, and enforces tenant/role authorization on live read-only queries through MCP.
- **Bad:** Higher prompt/tool-calling complexity, external LLM API cost/latency, and strict need to test read-only and tenant-isolation boundaries.
