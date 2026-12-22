CREATE TABLE IF NOT EXISTS event_embedding (
    event_id UUID PRIMARY KEY,
    account_id UUID NOT NULL,
    data JSONB,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    done_at TIMESTAMPTZ,
    failed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_event_embedding_due ON event_embedding (next_attempt_at, event_id)
    WHERE done_at IS NULL AND failed_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_outbox_closed ON outbox_event (occurred_at, id)
    WHERE type = 'AlertClosed';
