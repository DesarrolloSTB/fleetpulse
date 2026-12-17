"""FTW-10 RAG spike: chunk three FleetPulse docs, embed them into pgvector,
then answer one question by cosine similarity search.

Without API keys this is an explicitly labelled DEMO: embeddings are deterministic
hashes and the retrieved chunks are printed instead of an LLM answer.
"""

from __future__ import annotations

import argparse
import hashlib
import os
import re
from dataclasses import dataclass
from pathlib import Path

import psycopg
from dotenv import load_dotenv
from pgvector.psycopg import register_vector

HERE = Path(__file__).resolve().parent
DOCS_DIR = HERE / "docs"
TABLE = "ftw10_chunks"
DEMO_DIM = 256
DEFAULT_QUESTION = "How much does the Growth plan cost and what does it include?"


@dataclass(frozen=True)
class Chunk:
    doc_name: str
    chunk_index: int
    content: str


def load_chunks() -> list[Chunk]:
    """Split each markdown doc into small, overlapping-free chunks."""
    chunks: list[Chunk] = []
    for path in sorted(DOCS_DIR.glob("*.md")):
        text = path.read_text(encoding="utf-8")
        units: list[str] = []
        for line in text.splitlines():
            line = line.strip()
            if not line:
                continue
            if line.startswith("#") or len(line) <= 160:
                units.append(line)
            else:
                units.extend(re.split(r"(?<=[.!?])\s+", line))
        pieces: list[str] = []
        current = ""
        for unit in units:
            candidate = f"{current} {unit}".strip()
            if len(candidate) <= 320:
                current = candidate
            else:
                if current:
                    pieces.append(current)
                current = unit
        if current:
            pieces.append(current)
        chunks.extend(Chunk(path.name, i, piece) for i, piece in enumerate(pieces))
    return chunks


STOPWORDS = {
    "a", "an", "and", "are", "as", "at", "be", "by", "can", "does", "for",
    "from", "how", "in", "is", "it", "of", "on", "or", "that", "the",
    "this", "to", "what", "when", "where", "why", "with",
}


def hashing_embedding(text: str) -> list[float]:
    """DEMO embedding: signed hashed word/stem/trigram features, deterministic."""
    tokens = [
        token for token in re.findall(r"[a-z0-9_]+", text.lower())
        if token not in STOPWORDS and len(token) > 2
    ]
    features = list(tokens)
    features += [token[:4] for token in tokens]
    features += [token[i:i + 3] for token in tokens for i in range(len(token) - 2)]
    features += [f"{a}_{b}" for a, b in zip(tokens, tokens[1:])]
    vector = [0.0] * DEMO_DIM
    for feature in features:
        digest = hashlib.blake2b(feature.encode("utf-8"), digest_size=8).digest()
        value = int.from_bytes(digest, "big")
        vector[value % DEMO_DIM] += 1.0 if (value >> 8) & 1 else -1.0
    norm = sum(x * x for x in vector) ** 0.5
    return [x / norm for x in vector] if norm else vector


def openai_embeddings(texts: list[str], api_key: str) -> list[list[float]]:
    from openai import OpenAI

    response = OpenAI(api_key=api_key).embeddings.create(
        model="text-embedding-3-small", input=texts
    )
    return [item.embedding for item in response.data]


def vector_literal(values: list[float]) -> str:
    return "[" + ",".join(f"{x:.9f}" for x in values) + "]"


def store_chunks(connection, chunks: list[Chunk], embeddings: list[list[float]]) -> None:
    with connection.cursor() as cursor:
        cursor.execute("CREATE EXTENSION IF NOT EXISTS vector")
        cursor.execute(
            f"""CREATE TABLE IF NOT EXISTS {TABLE} (
                id BIGSERIAL PRIMARY KEY,
                doc_name TEXT NOT NULL,
                chunk_index INTEGER NOT NULL,
                content TEXT NOT NULL,
                embedding vector
            )"""
        )
        cursor.execute(f"DELETE FROM {TABLE}")
        cursor.executemany(
            f"INSERT INTO {TABLE} (doc_name, chunk_index, content, embedding) "
            "VALUES (%s, %s, %s, %s::vector)",
            [
                (chunk.doc_name, chunk.chunk_index, chunk.content, vector_literal(emb))
                for chunk, emb in zip(chunks, embeddings)
            ],
        )
    connection.commit()


def retrieve(connection, query_embedding: list[float], top_k: int):
    literal = vector_literal(query_embedding)
    with connection.cursor() as cursor:
        cursor.execute(
            f"""SELECT doc_name, chunk_index, content,
                       1 - (embedding <=> %s::vector) AS similarity
                FROM {TABLE}
                ORDER BY embedding <=> %s::vector
                LIMIT %s""",
            (literal, literal, top_k),
        )
        return cursor.fetchall()


def llm_answer(question: str, rows, anthropic_key: str | None, openai_key: str | None) -> str:
    context = "\n\n".join(f"[{r[0]} #{r[1]}] {r[2]}" for r in rows)
    prompt = (
        "Answer the question using only the context below. If the context is "
        "insufficient, say so. Keep the answer short.\n\n"
        f"CONTEXT:\n{context}\n\nQUESTION: {question}"
    )
    if anthropic_key:
        from anthropic import Anthropic

        message = Anthropic(api_key=anthropic_key).messages.create(
            model=os.getenv("ANTHROPIC_MODEL", "claude-haiku-4-5"),
            max_tokens=300,
            messages=[{"role": "user", "content": prompt}],
        )
        return "ANSWER (Claude): " + "".join(
            block.text for block in message.content if block.type == "text"
        )
    if openai_key:
        from openai import OpenAI

        response = OpenAI(api_key=openai_key).chat.completions.create(
            model=os.getenv("OPENAI_CHAT_MODEL", "gpt-4o-mini"),
            max_tokens=300,
            messages=[{"role": "user", "content": prompt}],
        )
        return "ANSWER (OpenAI): " + (response.choices[0].message.content or "")
    return "DEMO: no API key set, so retrieved chunks are printed instead of an LLM answer."


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--question", default=DEFAULT_QUESTION)
    parser.add_argument("--top-k", type=int, default=3)
    args = parser.parse_args()
    load_dotenv(HERE / ".env")

    chunks = load_chunks()
    anthropic_key = os.getenv("ANTHROPIC_API_KEY") or None
    openai_key = os.getenv("OPENAI_API_KEY") or None

    if openai_key:
        print("Embeddings: OpenAI text-embedding-3-small")
        embeddings = openai_embeddings([c.content for c in chunks], openai_key)
        question_embedding = openai_embeddings([args.question], openai_key)[0]
    else:
        print(
            f"DEMO EMBEDDINGS: deterministic signed hashing, {DEMO_DIM} dimensions "
            "(no OPENAI_API_KEY set)"
        )
        embeddings = [hashing_embedding(c.content) for c in chunks]
        question_embedding = hashing_embedding(args.question)

    dsn = os.getenv(
        "DATABASE_URL",
        "postgresql://fleetpulse:fleetpulse@localhost:55432/fleetpulse_rag",
    )
    # No server-side prepared statements: keeps the script portable to small
    # Postgres wire-compatible servers (e.g. the PGlite verification helper).
    with psycopg.connect(dsn, prepare_threshold=None) as connection:
        register_vector(connection)
        store_chunks(connection, chunks, embeddings)
        rows = retrieve(connection, question_embedding, args.top_k)

    print(f"Question: {args.question}")
    print(f"Stored {len(chunks)} chunks from {len(set(c.doc_name for c in chunks))} docs in pgvector.")
    print("Top chunks by cosine similarity:")
    for rank, (doc_name, chunk_index, content, similarity) in enumerate(rows, start=1):
        print(f"  {rank}. {doc_name} #{chunk_index} (similarity={similarity:.4f})")
        print(f"     {content}")
    print(llm_answer(args.question, rows, anthropic_key, openai_key))


if __name__ == "__main__":
    main()
