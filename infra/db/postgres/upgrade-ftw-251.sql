-- FTW-251: the off-route alert waits for the vehicle on the road, and only one alert of each type is open.
BEGIN;

ALTER TABLE trip_route ADD COLUMN IF NOT EXISTS reached_road BOOLEAN NOT NULL DEFAULT FALSE;

-- The index had only three types, so two replicas could open the others twice. The oldest one stays open.
-- Dropping it first also blocks new alerts until the end.
DROP INDEX IF EXISTS uk_alert_open_watch_type;

UPDATE alert a SET closed_at = NOW()
WHERE a.closed_at IS NULL AND a.type <> 'SOS'
  AND EXISTS (SELECT FROM alert b
              WHERE b.vehicle_id = a.vehicle_id AND b.type = a.type AND b.closed_at IS NULL
                AND (b.started_at, b.id) < (a.started_at, a.id));

CREATE UNIQUE INDEX uk_alert_open_watch_type ON alert (vehicle_id, type)
    WHERE closed_at IS NULL AND type <> 'SOS';

COMMIT;
