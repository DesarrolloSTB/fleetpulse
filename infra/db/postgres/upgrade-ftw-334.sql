-- FTW-334: the drivers who can add trips to their vehicle, and who added each trip.
ALTER TABLE user_profile ADD COLUMN IF NOT EXISTS can_add_trips BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE trip_route ADD COLUMN IF NOT EXISTS added_by VARCHAR(150);
