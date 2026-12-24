-- FTW-203: archive vehicles instead of physically deleting them.
BEGIN;

ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS state VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS archived_at TIMESTAMPTZ;

ALTER TABLE vehicle DROP CONSTRAINT IF EXISTS vehicle_state_check;
ALTER TABLE vehicle ADD CONSTRAINT vehicle_state_check
    CHECK (state IN ('ACTIVE', 'ARCHIVED'));

ALTER TABLE vehicle DROP CONSTRAINT IF EXISTS vehicle_archived_at_check;
ALTER TABLE vehicle ADD CONSTRAINT vehicle_archived_at_check CHECK (
    (state = 'ACTIVE' AND archived_at IS NULL) OR
    (state = 'ARCHIVED' AND archived_at IS NOT NULL)
);

COMMIT;
