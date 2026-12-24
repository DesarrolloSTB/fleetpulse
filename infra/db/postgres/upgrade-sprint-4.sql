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

-- FTW-192: vehicle type (existing vehicles default to TRUCK), per-account plate uniqueness,
-- optional IMEI and drop gps_device.ownership.
ALTER TABLE vehicle ADD COLUMN IF NOT EXISTS type VARCHAR(20);
UPDATE vehicle SET type = 'TRUCK' WHERE type IS NULL;
ALTER TABLE vehicle ALTER COLUMN type SET NOT NULL;
ALTER TABLE vehicle DROP CONSTRAINT IF EXISTS vehicle_type_check;
ALTER TABLE vehicle ADD CONSTRAINT vehicle_type_check
    CHECK (type IN ('CAR', 'PICKUP', 'TRUCK', 'BUS', 'MOTORCYCLE'));

ALTER TABLE vehicle DROP CONSTRAINT IF EXISTS vehicle_plate_key;
ALTER TABLE vehicle DROP CONSTRAINT IF EXISTS vehicle_account_id_plate_key;
ALTER TABLE vehicle ADD CONSTRAINT vehicle_account_id_plate_key UNIQUE (account_id, plate);

ALTER TABLE gps_device ALTER COLUMN imei DROP NOT NULL;
ALTER TABLE gps_device DROP COLUMN IF EXISTS ownership;

-- FTW-184: PENDING_PAYMENT account status and signup vehicle/contact fields.
ALTER TABLE account DROP CONSTRAINT IF EXISTS account_status_check;
ALTER TABLE account ADD CONSTRAINT account_status_check
    CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'GRACE', 'READ_ONLY', 'CANCELED'));
ALTER TABLE account ADD COLUMN IF NOT EXISTS gps_vehicles INT NOT NULL DEFAULT 0;
ALTER TABLE account ADD COLUMN IF NOT EXISTS phone_vehicles INT NOT NULL DEFAULT 0;
ALTER TABLE account ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(30);
ALTER TABLE account ADD COLUMN IF NOT EXISTS city VARCHAR(100);
ALTER TABLE account ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

-- FTW-194: keep the phone device visible after its credential is revoked.
CREATE TABLE IF NOT EXISTS phone_tracker_link (
    device_id UUID PRIMARY KEY REFERENCES gps_device (id) ON DELETE CASCADE,
    linked_by UUID REFERENCES user_profile (id) ON DELETE SET NULL,
    token_digest BYTEA CHECK (octet_length(token_digest) = 32)
);

-- Revocation survives a round trip from vehicle A to B and back to A.
CREATE OR REPLACE FUNCTION revoke_reassigned_phone() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE phone_tracker_link l SET token_digest = NULL
    FROM gps_device d
    WHERE d.id = l.device_id AND d.vehicle_id = OLD.id
      AND ((OLD.driver_id IS DISTINCT FROM NEW.driver_id AND l.linked_by = OLD.driver_id)
        OR (OLD.owner_id IS DISTINCT FROM NEW.owner_id AND l.linked_by = OLD.owner_id));
    RETURN NEW;
END;
$$;

CREATE OR REPLACE TRIGGER revoke_reassigned_phone
AFTER UPDATE OF driver_id, owner_id ON vehicle
FOR EACH ROW EXECUTE FUNCTION revoke_reassigned_phone();

-- FTW-77: Stripe customer/subscription ids, event ordering and webhook idempotency.
ALTER TABLE account ADD COLUMN IF NOT EXISTS stripe_customer_id VARCHAR(255);
ALTER TABLE account ADD COLUMN IF NOT EXISTS stripe_subscription_id VARCHAR(255);
ALTER TABLE account ADD COLUMN IF NOT EXISTS last_event_at TIMESTAMPTZ;
CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_gateway_id ON payment (gateway_id);
-- FTW-77 review: the last signup checkout session of the account, so only one open session
-- exists per account and two paid checkouts cannot create two subscriptions.
ALTER TABLE account ADD COLUMN IF NOT EXISTS open_checkout_session_id VARCHAR(255);

-- FTW-77 review: accounts from before the paid counts stored 0/0 and could not add vehicles.
-- Backfill once from their registered vehicles (no device counts as PHONE), only while both counts are
-- still 0, so an account that already paid keeps its numbers.
UPDATE account a SET
    phone_vehicles = (SELECT COUNT(*) FROM vehicle v LEFT JOIN gps_device d ON d.vehicle_id = v.id
                      WHERE v.account_id = a.id AND COALESCE(d.type, 'PHONE') = 'PHONE'),
    gps_vehicles = (SELECT COUNT(*) FROM vehicle v JOIN gps_device d ON d.vehicle_id = v.id
                    WHERE v.account_id = a.id AND d.type <> 'PHONE')
WHERE a.phone_vehicles = 0 AND a.gps_vehicles = 0;

-- FTW-201: phone, multiple account admins, and main admin flag.
ALTER TABLE user_profile ADD COLUMN IF NOT EXISTS phone VARCHAR(30);
ALTER TABLE user_profile ADD COLUMN IF NOT EXISTS is_main_admin BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE user_profile SET is_main_admin = TRUE
WHERE role = 'ACCOUNT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM user_profile main
      WHERE main.account_id = user_profile.account_id
        AND main.is_main_admin = TRUE
  );

-- FTW-186: SOS idempotency, sent/received timestamps, attend note, and emergency contact.
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS alert_id UUID REFERENCES alert (id) ON DELETE CASCADE;
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS client_id UUID;
DROP INDEX IF EXISTS idx_sos_event_client_id;
CREATE UNIQUE INDEX IF NOT EXISTS idx_sos_event_vehicle_client ON sos_event (vehicle_id, client_id) WHERE client_id IS NOT NULL;
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS received_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS published_at TIMESTAMPTZ;
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS contact_notified_at TIMESTAMPTZ;
ALTER TABLE sos_event ADD COLUMN IF NOT EXISTS attend_note VARCHAR(500);
ALTER TABLE sos_event DROP CONSTRAINT IF EXISTS sos_event_attended_by_fkey;
ALTER TABLE sos_event ADD CONSTRAINT sos_event_attended_by_fkey
    FOREIGN KEY (attended_by) REFERENCES user_profile (id) ON DELETE SET NULL;
ALTER TABLE sos_event ALTER COLUMN position DROP NOT NULL; -- an SOS is saved even without a position

CREATE TABLE IF NOT EXISTS emergency_contact (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    email VARCHAR(255) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMIT;
