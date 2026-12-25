-- FTW-289: one GPS and one backup phone for each vehicle. Run it once in QA and PROD before the new core-api.
BEGIN;
ALTER TABLE gps_device DROP CONSTRAINT IF EXISTS gps_device_vehicle_id_key;
CREATE UNIQUE INDEX IF NOT EXISTS idx_gps_device_gps ON gps_device (vehicle_id) WHERE type <> 'PHONE';
CREATE UNIQUE INDEX IF NOT EXISTS idx_gps_device_phone ON gps_device (vehicle_id) WHERE type = 'PHONE';
COMMIT;
