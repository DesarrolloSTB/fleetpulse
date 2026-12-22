# FTW-80: RAG over pgvector with account data, manuals and policies

| Field | Value |
| --- | --- |
| Jira | [FTW-80](https://brunosapedro123.atlassian.net/browse/FTW-80) (spec written in [FTW-69](https://brunosapedro123.atlassian.net/browse/FTW-69)) |
| Owner | Esteban Narváez (Backend) |
| Sprint | Sprint 5B |
| Spec status | Draft |
| Course requirement | #21 RAG and #25 Embeddings architecture (Confluence 1.3 Scope and technology checklist) |
| Product requirement | US-17 Ask the AI assistant, criterion 2 (FR-17); NFR-07 account isolation |
| Branch | `feature/FTW-80-rag` |

## 1. Context

The Business account admin types "trips to Guayaquil that arrived late" and gets results by
meaning, not only by exact words (US-17 #2). The assistant (FTW-78) also uses the same
knowledge to answer with **citations**, so the admin can see where each answer comes from.

RAG means: split texts into small pieces (chunks), turn each chunk into a vector (embedding),
store the vectors, and for each question find the closest chunks and give them to the LLM.
ADR-009 decides to store the vectors in PostgreSQL with pgvector, so no new database is needed.

What exists today:

- `infra/db/postgres/schema.sql`: `CREATE EXTENSION vector` and the table `knowledge_chunk`
  (`account_id`, `source`, `text`, `embedding VECTOR(1536)`).
- `packages/api-contract`: `POST /assistant/search` (`SearchInput.query`, `limit` 1 to 20) and
  `POST /assistant/ask` (FTW-78).
- The FTW-10 spike (`docs/spikes/ftw-10/rag`) split 3 documents into 9 chunks, stored them in
  pgvector and searched with cosine distance (`<=>`), in DEMO mode without a real embedding
  model.
- The CMS (Strapi, FTW-58) has `legal-page` (terms and usage policies). It has no manual type.

Depends on: ADR-009, FTW-10 (spike), FTW-78 (assistant), FTW-58 (CMS), FTW-43 (alerts and
SOS in core-api), Confluence 2.1, 5.1, 8.1, 11.2.

## 2. Requirement

- **Course requirement:** #21: answers use retrieved account knowledge. #25: a clear
  embeddings flow (ingest, chunk, embed, store, retrieve).
- **Product requirement:** US-17 #2, and NFR-07: no account ever gets another account's data.
- **In scope:**
  - Ingest: CMS usage policies and manuals (shared by every account), and the closed alerts
    and SOS events of each account.
  - Chunking and embeddings saved in `knowledge_chunk`.
  - Top-k search always filtered by the account of the token.
  - `POST /assistant/search` and citations in the answers of `/assistant/ask`.
  - "No information" when nothing relevant is found.
  - Evaluation with 10 questions, at least 8 correct.
  - Reindex on CMS publish and for new closed alerts and SOS.
- **Out of scope:**
  - The search screen in the fleet app.
  - Live data (vehicle status, trips of today): the MCP tools of FTW-78 give it.
  - Positions history: too large and already served by FTW-74.

## 3. Contract

**Sources:**

| Source | `account_id` | Text of each chunk | When it is indexed |
| --- | --- | --- | --- |
| CMS `legal-page` and manuals | `NULL` (shared) | Page text split into chunks | On the CMS publish webhook |
| Closed alert | Owner account | "Over speed, PBA-1234, 92 km/h, 2026-12-08 10:12, closed 10:15" | When it closes, plus a nightly catch-up |
| Attended SOS | Owner account | "SOS, PBA-1234, raised 08:40, attended by admin 08:43" | When it is attended, plus a nightly catch-up |

**Chunking and embeddings:**

- Chunks of about 500 tokens with 50 tokens of overlap; one chunk per alert or SOS event.
- Embedding model with 1536 dimensions (the size of `knowledge_chunk.embedding`), called
  through Spring AI `EmbeddingModel`.
- `source` keeps a readable reference used as the citation, for example
  `cms:legal-page/usage-policy#2` or `alert:<uuid>`.

**Retrieval (always the same SQL filter):**

```sql
SELECT source, text, 1 - (embedding <=> :query) AS score
FROM knowledge_chunk
WHERE account_id = :accountFromToken OR account_id IS NULL
ORDER BY embedding <=> :query
LIMIT :k;
```

- `k` = `limit` of the request (default 5). Chunks with `score` under a configured minimum
  (`RAG_MIN_SCORE`) are dropped. If none is left, the answer is "There is no information about
  that in your account".
- The account comes only from the token, never from the request body.

**API (contract changes in this task):**

| Endpoint | Change |
| --- | --- |
| `POST /assistant/search` | Each item also returns `source` and `snippet` (first 200 characters) |
| `POST /assistant/ask` | `AskResult` adds `sources`: list of `{ source, snippet }` used in the answer |
| `POST /assistant/index/cms` | Internal, called by the CMS webhook with a shared secret; not routed by the gateway |

**Architecture (hexagonal, `com.fleetpulse.assistant`):**

| Layer | Piece |
| --- | --- |
| Input adapters | `SearchController`, `CmsWebhookController`, nightly `ReindexJob` |
| Application | `SearchKnowledge`, `IndexDocument` use cases |
| Output ports | `KnowledgeStore`, `Embeddings`, `CmsContent`, `AccountEvents` |
| Output adapters | `PgVectorKnowledgeStore` (SQL on `knowledge_chunk`), Spring AI `EmbeddingModel`, Strapi REST client, core-api client |

## 4. Acceptance criteria

From 2.1 (US-17) and the Jira task.

| # | Given | When | Then |
| --- | --- | --- | --- |
| 1 | The search box | I type "trips to Guayaquil that arrived late" | I get results by meaning, not only by exact words (US-17 #2) |
| 2 | An answer of the assistant | It uses retrieved knowledge | It lists the sources it used |
| 3 | Two accounts with alerts | Account A searches | No chunk of account B is returned, in search or in answers (US-17 #5, NFR-07) |
| 4 | A question with no related knowledge | I ask it | The answer says there is no information, and nothing is invented |
| 5 | A CMS policy page | An editor publishes a change | The new text is searchable after the webhook, without a deploy |
| 6 | 10 evaluation questions with expected sources | They run in QA | At least 8 are correct |

## 5. Test plan

| Level | What is tested | Tool | Where it runs |
| --- | --- | --- | --- |
| Unit | Chunking sizes and overlap, citation format, "no information" below the minimum score | JUnit 5 | CI on every PR |
| Integration | Account filter with two accounts; shared chunks visible to both | Testcontainers (`pgvector/pgvector` image) with a fake embedding model | CI on every PR |
| Evaluation | 10 questions with expected sources, at least 8 correct | Script with the real embedding model and LLM | QA |

Test case IDs from 8.1 covered by this task: TC-US17-02, TC-US17-05, TC-NFR07.

## 6. Observability (ODD)

- Log per search: account, number of results, best score and duration. The query text is not
  logged.
- Log per index run: source, chunks written, errors.
- Embedding and CMS errors go to Sentry.
- Check: the number of chunks per account and the date of the last CMS reindex.

## 7. QA and production impact

- **Validation in QA:** run the 10-question evaluation; search with two test accounts and
  check isolation; publish a CMS change and search for it.
- **Promotion to production:** in the weekly `test` → `main` PR, after the QA check passes
  (Confluence 6.1).
- **Configuration per environment:** embedding key in Secrets Manager; QA and PROD use their
  own databases, so their indexes are apart. `RAG_MIN_SCORE`, CMS webhook secret.
- **Rollback:** revert the PR; the chunks can be deleted and rebuilt with a full reindex.

## 8. Risks and open points

- `knowledge_chunk.account_id` is `NOT NULL`; shared CMS chunks need it nullable (schema
  change in this task).
- The CMS has no manual content type: add one in the CMS, or start with `legal-page` only.
- 1536 dimensions fixes the embedding model family; the provider is chosen with FTW-78.
- The contract changes (`source`, `snippet`, `sources`) must be merged before the frontend
  uses them.

## 9. Links

- Jira: FTW-80, FTW-69, FTW-78, FTW-82
- Confluence: 2.1 (US-17), 5.1, 8.1, 11.2 Spike, ADR-009
- Pull request: <link when opened>

## First part (Sprint 5B)

Done in this branch, so the assistant has something to cite before the CMS part:

- Four guides in `apps/backend/services/assistant/src/main/resources/knowledge/` (live map,
  vehicles and users, sharing links, phone as GPS), shared by every account (`account_id` null).
- They are indexed when the service starts and checked every hour. An advisory lock lets one replica
  index at a time, and a text that did not change is not embedded again.
- `POST /assistant/search` returns `source`, `snippet` and `score`; `/assistant/ask` adds
  `sources`. The account comes from the token; a user without an account gets no results.
- No embedding provider (`ASSISTANT_EMBEDDING_PROVIDER=none`, the default): search answers 503
  and ask works without documents.

Still pending: CMS policies, closed alerts and SOS events, reindex on publish, and the
evaluation with 10 questions. Removing a heading from a guide does not delete its old chunk yet, and
changing the embedding model needs an empty `knowledge_chunk` table first.
