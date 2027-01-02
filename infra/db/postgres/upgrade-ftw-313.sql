-- FTW-313: since when a vehicle is watched. The types of the alerts are in upgrade-ftw-376.sql. It can run many times.
ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS watch_since TIMESTAMPTZ;
UPDATE vehicle SET watch_since = NOW() WHERE watch AND watch_since IS NULL;
