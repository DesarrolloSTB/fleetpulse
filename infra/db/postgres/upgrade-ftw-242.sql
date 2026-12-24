-- FTW-242: a trip has several routes. Each trip of FTW-199 becomes a trip with one route.
BEGIN;

CREATE TABLE IF NOT EXISTS trip_route (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    position SMALLINT NOT NULL,
    saved_route_id UUID REFERENCES saved_route (id) ON DELETE SET NULL,
    reversed BOOLEAN NOT NULL DEFAULT FALSE,
    customer_id UUID REFERENCES customer (id),
    origin JSONB NOT NULL,
    destination JSONB NOT NULL,
    planned_geometry JSONB NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PLANNED', 'ACTIVE', 'ARRIVED', 'CANCELED')),
    near_origin_since TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    near_destination_since TIMESTAMPTZ,
    arrived_at TIMESTAMPTZ,
    arrived_position JSONB,
    arrived_far BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_trip_route_one_active ON trip_route (trip_id) WHERE status = 'ACTIVE';
CREATE INDEX IF NOT EXISTS idx_trip_route_trip ON trip_route (trip_id, position);
CREATE INDEX IF NOT EXISTS idx_trip_route_customer ON trip_route (customer_id);

ALTER TABLE share_link ADD COLUMN IF NOT EXISTS customer_id UUID REFERENCES customer (id) ON DELETE CASCADE;

-- The first run moves the data. In a later run the column is gone and there is nothing to move.
DO $$
BEGIN
    IF EXISTS (SELECT FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'trip' AND column_name = 'customer_id') THEN
        INSERT INTO trip_route (trip_id, position, saved_route_id, customer_id, origin, destination, planned_geometry, status,
                                started_at, near_destination_since, arrived_at, arrived_position, arrived_far)
        SELECT id, 1,
               (SELECT r.id FROM saved_route r JOIN vehicle v ON v.account_id = r.account_id
                WHERE v.id = trip.vehicle_id AND r.geometry = trip.planned_geometry LIMIT 1),
               customer_id, origin, destination, planned_geometry,
               CASE WHEN status <> 'ENDED' THEN status WHEN arrived_at IS NULL THEN 'CANCELED' ELSE 'ARRIVED' END,
               started_at, near_destination_since, arrived_at, arrived_position, arrived_far
        FROM trip;

        UPDATE share_link l SET customer_id = t.customer_id FROM trip t WHERE t.id = l.trip_id;
    END IF;
END $$;

ALTER TABLE trip
    DROP COLUMN IF EXISTS customer_id,
    DROP COLUMN IF EXISTS origin,
    DROP COLUMN IF EXISTS destination,
    DROP COLUMN IF EXISTS planned_geometry,
    DROP COLUMN IF EXISTS near_destination_since,
    DROP COLUMN IF EXISTS arrived_position,
    DROP COLUMN IF EXISTS arrived_far;

CREATE UNIQUE INDEX IF NOT EXISTS uk_share_link_trip_customer ON share_link (trip_id, customer_id) WHERE kind = 'TRIP';

COMMIT;
