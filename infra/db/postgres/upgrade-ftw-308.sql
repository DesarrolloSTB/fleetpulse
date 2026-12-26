-- FTW-308: a trip keeps its driver, its kilometers and its time. It can run many times.
-- The trips that had already arrived stay without totals: only the ones in progress are measured.
ALTER TABLE trip_route
    ADD COLUMN IF NOT EXISTS driver_name VARCHAR(150),
    ADD COLUMN IF NOT EXISTS distance_km DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS moving_minutes DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS measured BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE trip_route ALTER COLUMN measured SET DEFAULT FALSE;
UPDATE trip_route SET measured = FALSE WHERE measured AND status IN ('PLANNED', 'ACTIVE');
