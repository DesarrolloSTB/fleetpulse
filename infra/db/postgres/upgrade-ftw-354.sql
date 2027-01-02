-- FTW-354: the phones ring with more alerts than the SOS, so the alert knows if they rang.
ALTER TABLE alert ADD COLUMN IF NOT EXISTS phones_rang_at TIMESTAMPTZ;
ALTER TABLE alert ADD COLUMN IF NOT EXISTS phones_cleared_at TIMESTAMPTZ;
ALTER TABLE sos_event DROP COLUMN IF EXISTS phones_rang_at, DROP COLUMN IF EXISTS phones_cleared_at;
CREATE INDEX IF NOT EXISTS idx_alert_phones ON alert (started_at)
    WHERE type IN ('SOS', 'POWER_CUT', 'ENGINE_ON', 'MOVED') AND phones_cleared_at IS NULL;
