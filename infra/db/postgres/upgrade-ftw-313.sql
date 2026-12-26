-- FTW-313: since when a vehicle is watched, and the alert of a vehicle that moves. It can run many times.
ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS watch_since TIMESTAMPTZ;
UPDATE vehicle SET watch_since = NOW() WHERE watch AND watch_since IS NULL;

ALTER TABLE alert
    DROP CONSTRAINT IF EXISTS alert_type_check,
    ADD CONSTRAINT alert_type_check CHECK (type IN
        ('SOS', 'OFF_ROUTE', 'OVER_SPEED', 'LOW_BATTERY', 'POWER_CUT', 'NO_SIGNAL', 'ENGINE_ON', 'MOVED'));
