-- FTW-331: a new route can be only for one trip, and then it is not in Saved routes. It can run many times.
ALTER TABLE saved_route ADD COLUMN IF NOT EXISTS listed BOOLEAN NOT NULL DEFAULT TRUE;
