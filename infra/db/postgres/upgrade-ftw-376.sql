-- FTW-376: zones, the vehicles inside them, and every type of alert. It can run many times.
CREATE TABLE IF NOT EXISTS zone (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    name VARCHAR(80) NOT NULL,
    lat DOUBLE PRECISION NOT NULL,
    lon DOUBLE PRECISION NOT NULL,
    radius INT NOT NULL CHECK (radius BETWEEN 50 AND 5000), -- meters
    notice VARCHAR(5) CHECK (notice IN ('ENTER', 'LEAVE', 'BOTH')), -- NULL: nobody is told
    notice_from TIME, -- NULL: at any hour
    notice_until TIME,
    placed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), -- when its circle was made or moved
    UNIQUE (account_id, name)
);

CREATE TABLE IF NOT EXISTS zone_visit (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    zone_id UUID NOT NULL REFERENCES zone (id) ON DELETE CASCADE,
    vehicle_id UUID NOT NULL REFERENCES vehicle (id) ON DELETE CASCADE,
    entered_at TIMESTAMPTZ NOT NULL,
    confirmed BOOLEAN NOT NULL, -- with the second position inside
    left_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_zone_visit_open ON zone_visit (vehicle_id, zone_id) WHERE left_at IS NULL;

ALTER TABLE alert
    DROP CONSTRAINT IF EXISTS alert_type_check,
    ADD CONSTRAINT alert_type_check CHECK (type IN
        ('SOS', 'OFF_ROUTE', 'OVER_SPEED', 'LOW_BATTERY', 'POWER_CUT', 'NO_SIGNAL', 'ENGINE_ON', 'MOVED',
         'ZONE_ENTERED', 'ZONE_LEFT'));
