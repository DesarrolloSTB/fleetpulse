-- FTW-335: the other ways of a saved route. It can run many times.
CREATE TABLE IF NOT EXISTS route_way (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id UUID NOT NULL REFERENCES saved_route (id) ON DELETE CASCADE,
    trip_route_id UUID UNIQUE REFERENCES trip_route (id) ON DELETE SET NULL,
    -- Without a name, it waits for the answer of the admin
    name VARCHAR(120),
    geometry JSONB NOT NULL,
    distance_km DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_route_way_route ON route_way (route_id);
