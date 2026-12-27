-- FTW-120: the SOS rings on the phones of the admins and of the owner, also with the app closed.
CREATE TABLE IF NOT EXISTS sos_phone (
    id VARCHAR(22) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES user_profile (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_sos_phone_user ON sos_phone (user_id);
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS phones_rang_at TIMESTAMPTZ;
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS phones_cleared_at TIMESTAMPTZ;
