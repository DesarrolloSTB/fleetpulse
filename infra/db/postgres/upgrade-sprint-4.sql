-- Brings a Sprint 3 database to the Sprint 4 schema: schema.sql does not change existing tables.
-- Run it in QA and PROD together with the deploy: the old core-api cannot read GT06 and the new one
-- cannot read COBAN. It can run more than once.
--   psql -v ON_ERROR_STOP=1 -f upgrade-sprint-4.sql
BEGIN;

-- FTW-180: permission to create share links, on by default.
ALTER TABLE user_profile ADD COLUMN IF NOT EXISTS can_share_links BOOLEAN NOT NULL DEFAULT TRUE;

-- FTW-170: GT06 (WanWay GS10G) replaces COBAN.
ALTER TABLE gps_device DROP CONSTRAINT IF EXISTS gps_device_type_check;
UPDATE gps_device SET type = 'GT06' WHERE type = 'COBAN';
ALTER TABLE gps_device ADD CONSTRAINT gps_device_type_check
    CHECK (type IN ('GT06', 'PHONE', 'OSMAND'));

ALTER TABLE sos_event DROP CONSTRAINT IF EXISTS sos_event_source_check;
UPDATE sos_event SET source = 'GT06' WHERE source = 'COBAN';
ALTER TABLE sos_event ADD CONSTRAINT sos_event_source_check CHECK (source IN ('APP', 'GT06'));

COMMIT;
