-- FTW-307: an alert keeps the place where it started. It can run many times. The old alerts stay without a place.
ALTER TABLE alert
    ADD COLUMN IF NOT EXISTS lat DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS lon DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS position_at TIMESTAMPTZ;
