-- FTW-197: configure vehicle monitoring and keep one active alert per watched type.
BEGIN;

ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS watch BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS watch_armed BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS speed_limit SMALLINT
    CHECK (speed_limit BETWEEN 1 AND 200);

CREATE UNIQUE INDEX IF NOT EXISTS uk_alert_open_watch_type ON alert (vehicle_id, type)
    WHERE closed_at IS NULL AND type IN ('NO_SIGNAL', 'ENGINE_ON', 'OVER_SPEED');

COMMIT;
