-- FTW-199: plan trips before they start and record the arrival point.
BEGIN;

ALTER TABLE trip DROP CONSTRAINT IF EXISTS trip_status_check;
ALTER TABLE trip ADD CONSTRAINT trip_status_check
    CHECK (status IN ('PLANNED', 'ACTIVE', 'ARRIVED', 'ENDED'));

ALTER TABLE trip ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ;
-- Older trips were created when they started.
UPDATE trip SET created_at = started_at WHERE created_at IS NULL;
ALTER TABLE trip
    ALTER COLUMN created_at SET DEFAULT NOW(),
    ALTER COLUMN created_at SET NOT NULL,
    ALTER COLUMN started_at DROP NOT NULL,
    ALTER COLUMN started_at DROP DEFAULT,
    ADD COLUMN IF NOT EXISTS near_destination_since TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS arrived_position JSONB,
    ADD COLUMN IF NOT EXISTS arrived_far BOOLEAN NOT NULL DEFAULT FALSE;

COMMIT;
