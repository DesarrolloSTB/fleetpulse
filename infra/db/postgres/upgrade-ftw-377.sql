-- How long a route takes, and when the trip of now arrives (FTW-377). It can run again.
ALTER TABLE saved_route ADD COLUMN IF NOT EXISTS duration_min DOUBLE PRECISION;
ALTER TABLE trip_route ADD COLUMN IF NOT EXISTS planned_minutes DOUBLE PRECISION;
ALTER TABLE trip_route ADD COLUMN IF NOT EXISTS expected_arrival TIMESTAMPTZ;
