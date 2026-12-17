# FTW-10 spike: RAG over three FleetPulse docs with pgvector

`rag_spike.py` reads the three short docs in `docs/`, chunks them, embeds them,
stores the vectors in PostgreSQL with the `vector` extension, and answers one
question with a cosine-similarity search.

## Run with Docker (the intended path)

From this directory:

```bash
cp .env.example .env
docker compose up -d
docker compose ps
uv sync
uv run python rag_spike.py
uv run python rag_spike.py --question "Can I stop an engine during an SOS?"
```

The `.env` file is gitignored. `docker compose down -v` removes the data volume.

## Provider behaviour

- No `ANTHROPIC_API_KEY` / `OPENAI_API_KEY`: **DEMO mode**. Embeddings are
  deterministic signed token hashes (256 dimensions, labelled in the output),
  and the script prints the retrieved chunks instead of inventing an LLM answer.
- `OPENAI_API_KEY` set: embeddings use `text-embedding-3-small` and the answer
  uses `gpt-4o-mini` (override with `OPENAI_CHAT_MODEL`).
- `ANTHROPIC_API_KEY` set: the answer uses Claude (`claude-haiku-4-5` by default,
  override with `ANTHROPIC_MODEL`). Anthropic does not publish an embeddings API,
  so embeddings stay in demo hashing mode unless an OpenAI key is also set.

Keys are read from the process environment or from `.env`; never commit them.

## Optional: verify without Docker

If the Docker daemon is unavailable, `tools/` contains a small PGlite
(Postgres compiled to WASM) socket server with the pgvector extension. It speaks
the PostgreSQL wire protocol, so the *same* Python script can be run against it:

```bash
cd tools
npm install
npm start          # listens on 127.0.0.1:55432, keep this terminal open
```

In a second terminal:

```bash
cd ..
uv sync
DATABASE_URL='postgresql://postgres:postgres@127.0.0.1:55432/postgres?sslmode=disable' \
  uv run python rag_spike.py
```

This is a verification aid, not the architecture being proposed: FleetPulse
should use the `pgvector/pgvector:0.8.7-pg16` container (or its managed PostgreSQL 16).
