-- FTW-346: a private link shows the trip, the driver and the way since it was created, and can end on the arrival.
-- The links of today have no created_at: they keep showing only the vehicle, as when somebody sent them.
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ;
ALTER TABLE share_link ALTER COLUMN created_at SET DEFAULT now();
ALTER TABLE share_link ADD COLUMN IF NOT EXISTS until_route_id UUID REFERENCES trip_route (id) ON DELETE CASCADE;
