# FTW-82: Search closed alerts by meaning

| Field | Value |
| --- | --- |
| Jira | [FTW-82](https://brunosapedro123.atlassian.net/browse/FTW-82) |
| Spec status | Draft |
| Course requirement | #21 Retrieval and #25 Embeddings |
| Product requirement | US-17 search by meaning and NFR-07 account isolation |

## 1. Context

Core API writes an AlertClosed event when it closes an alert. Sent events expire after 30 days.
Core API does not publish SosRaised yet. SOS event indexing is outside this task.

## 2. Requirement

Every five seconds, the assistant processes up to ten events. With no embedding key, the job
returns before reading the database. The assistant only reads the outbox.

## 3. Contract

| Source | Account | Text | Citation |
| --- | --- | --- | --- |
| AlertClosed | Event owner | Plate, alert type, value when present, start and end times, and place when present | alert followed by a colon and the event UUID |

The assistant copies each event into event_embedding, keyed by event ID. Replicas lock one
due row at a time with SKIP LOCKED. The chunk and completion time commit together.
The completed row keeps its ID for deduplication and drops its copy of the payload.

## 4. Acceptance criteria

| Given | When | Then |
| --- | --- | --- |
| A closed alert | Its owner searches or asks a question | The incident can appear in results or citations |
| Another account | It asks the same question | Its context and results exclude the incident |
| The same event ID | Two replicas see it | They write one chunk |
| A provider failure | A retry becomes due | The assistant retries from its local copy |
| Eight failures | The last attempt finishes | failed_at records the dead letter |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Optional alert details and missing key | JUnit | Assistant |
| Integration | Repeated collection, retry after outbox cleanup, retry limit and account filters in search and chat | PostgreSQL Testcontainers with pgvector and fixed embeddings | Assistant |

## 6. Observability

Inspect attempts, next_attempt_at and failed_at in event_embedding. Delays start at one minute
and double after each failure. Failed rows retain their payload.

## 7. QA and production impact

Apply upgrade-ftw-82.sql before deploying the assistant. Guide indexing writes shared chunks.
Closed alerts keep their account ID and remain searchable after outbox cleanup.

## 8. Risks and open points

An alert that expires before the assistant first collects it cannot be indexed from the outbox.

## 9. Links

See [outbox delivery](FTW-68.md) and [knowledge retrieval](FTW-80.md).
