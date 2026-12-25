-- FTW-278: a GPS without power has its own type of alert. It can run many times.
ALTER TABLE alert
    DROP CONSTRAINT IF EXISTS alert_type_check,
    ADD CONSTRAINT alert_type_check CHECK (type IN
        ('SOS', 'OFF_ROUTE', 'OVER_SPEED', 'LOW_BATTERY', 'POWER_CUT', 'NO_SIGNAL', 'ENGINE_ON'));
