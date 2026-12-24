ALTER TABLE knowledge_chunk ALTER COLUMN account_id DROP NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_knowledge_chunk_shared ON knowledge_chunk (source) WHERE account_id IS NULL;
