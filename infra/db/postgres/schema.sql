-- =============================================================================
-- FleetPulseWeb - PostgreSQL 16 + pgvector Relational Schema
-- Jira: FTW-5 · Confluence: 5.1 PostgreSQL entity-relationship diagram
-- Note:
--   - GPS position history lives in MongoDB (FTW-6, 5.2).
--   - Live state lives in Redis (FTW-7, 5.3).
--   - Immutable engine/door command audit log lives in Amazon DynamoDB
--     (FTW-96, 5.4, ADR-025). PostgreSQL keeps operational state only.
--   - Credentials and roles live in Keycloak (separate database).
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS vector;

-- 1. Tenants / Accounts (Personal, Fleet, Business)
CREATE TABLE IF NOT EXISTS account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(150) NOT NULL,
    plan VARCHAR(20) NOT NULL CHECK (plan IN ('PERSONAL', 'FLEET', 'BUSINESS')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'GRACE', 'READ_ONLY', 'CANCELED')),
    grace_until TIMESTAMPTZ,
    gps_vehicles INT NOT NULL DEFAULT 0,
    phone_vehicles INT NOT NULL DEFAULT 0,
    contact_phone VARCHAR(30),
    city VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    stripe_customer_id VARCHAR(255),
    stripe_subscription_id VARCHAR(255),
    last_event_at TIMESTAMPTZ,
    open_checkout_session_id VARCHAR(255)
);

-- 2. User profiles linked to Keycloak via keycloak_id (sub)
CREATE TABLE IF NOT EXISTS user_profile (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    keycloak_id VARCHAR(128) NOT NULL UNIQUE,
    role VARCHAR(30) NOT NULL CHECK (role IN ('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')),
    name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    phone VARCHAR(30),
    is_main_admin BOOLEAN NOT NULL DEFAULT FALSE,
    can_stop_engine BOOLEAN NOT NULL DEFAULT FALSE,
    can_share_links BOOLEAN NOT NULL DEFAULT TRUE,
    can_add_trips BOOLEAN NOT NULL DEFAULT FALSE,
    can_share_customer BOOLEAN NOT NULL DEFAULT FALSE, -- the link of a trip; can_share_links is the private one (FTW-345)
    also_drives BOOLEAN NOT NULL DEFAULT FALSE -- only for VEHICLE_OWNER: phone as GPS and SOS button (FTW-345)
);

-- 3. Vehicles
CREATE TABLE IF NOT EXISTS vehicle (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    driver_id UUID REFERENCES user_profile (id) ON DELETE SET NULL,
    plate VARCHAR(20) NOT NULL,
    type VARCHAR(20) NOT NULL CHECK (type IN ('CAR', 'PICKUP', 'TRUCK', 'BUS', 'MOTORCYCLE')),
    model VARCHAR(100) NOT NULL,
    engine_state VARCHAR(20) NOT NULL CHECK (engine_state IN ('ON', 'OFF', 'BLOCKED')),
    doors_state VARCHAR(20) NOT NULL CHECK (doors_state IN ('LOCKED', 'UNLOCKED')),
    watch BOOLEAN NOT NULL DEFAULT FALSE,
    watch_armed BOOLEAN NOT NULL DEFAULT FALSE,
    watch_since TIMESTAMPTZ, -- set only while watch is true (FTW-313)
    speed_limit SMALLINT CHECK (speed_limit BETWEEN 1 AND 200),
    state VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (state IN ('ACTIVE', 'ARCHIVED')),
    archived_at TIMESTAMPTZ,
    CONSTRAINT vehicle_archived_at_check CHECK (
        (state = 'ACTIVE' AND archived_at IS NULL) OR
        (state = 'ARCHIVED' AND archived_at IS NOT NULL)
    ),
    UNIQUE (account_id, plate)
);

-- FTW-369: a vehicle can have several owners, and all of them see the same.
CREATE TABLE IF NOT EXISTS vehicle_owner (
    vehicle_id UUID NOT NULL REFERENCES vehicle (id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES user_profile (id) ON DELETE CASCADE,
    PRIMARY KEY (vehicle_id, user_id)
);

-- 4. GPS Devices (one GPS and one backup phone for each vehicle; IMEI is unique here when present)
CREATE TABLE IF NOT EXISTS gps_device (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id UUID NOT NULL REFERENCES vehicle (id) ON DELETE CASCADE,
    imei VARCHAR(20) UNIQUE,
    type VARCHAR(20) NOT NULL CHECK (type IN ('GT06', 'PHONE', 'OSMAND')),
    installation_status VARCHAR(20) NOT NULL CHECK (installation_status IN ('PENDING', 'INSTALLED'))
);

-- FTW-289: the GPS of the truck and the phone of the driver on the same vehicle.
CREATE UNIQUE INDEX IF NOT EXISTS idx_gps_device_gps ON gps_device (vehicle_id) WHERE type <> 'PHONE';
CREATE UNIQUE INDEX IF NOT EXISTS idx_gps_device_phone ON gps_device (vehicle_id) WHERE type = 'PHONE';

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
      AND OLD.driver_id IS DISTINCT FROM NEW.driver_id AND l.linked_by = OLD.driver_id;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE TRIGGER revoke_reassigned_phone
AFTER UPDATE OF driver_id ON vehicle
FOR EACH ROW EXECUTE FUNCTION revoke_reassigned_phone();

-- FTW-369: the same for an owner who loses the vehicle.
CREATE OR REPLACE FUNCTION revoke_phone_of_owner() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE phone_tracker_link l SET token_digest = NULL
    FROM gps_device d
    WHERE d.id = l.device_id AND d.vehicle_id = OLD.vehicle_id AND l.linked_by = OLD.user_id;
    RETURN OLD;
END;
$$;

CREATE OR REPLACE TRIGGER revoke_phone_of_owner
AFTER DELETE ON vehicle_owner
FOR EACH ROW EXECUTE FUNCTION revoke_phone_of_owner();

-- 5. Customers (shipment recipients)
CREATE TABLE IF NOT EXISTS customer (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    email VARCHAR(255),
    phone VARCHAR(30),
    UNIQUE (account_id, name)
);

-- 6. Saved Routes
CREATE TABLE IF NOT EXISTS saved_route (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    origin JSONB NOT NULL,
    destination JSONB NOT NULL,
    geometry JSONB NOT NULL,
    calculation_type VARCHAR(20) NOT NULL CHECK (calculation_type IN ('TRUCK', 'CAR', 'STRAIGHT_LINE')),
    -- Empty for a straight line, and for a route saved before FTW-377
    duration_min DOUBLE PRECISION,
    -- False for a route that is only for one trip: it is not in Saved routes (FTW-331)
    listed BOOLEAN NOT NULL DEFAULT TRUE
);

-- 7. Trips (at most one ACTIVE trip per vehicle) and their routes, in order
CREATE TABLE IF NOT EXISTS trip (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id UUID NOT NULL REFERENCES vehicle (id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PLANNED', 'ACTIVE', 'ARRIVED', 'ENDED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    arrived_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_trip_one_active_per_vehicle
    ON trip (vehicle_id)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS trip_route (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    trip_id UUID NOT NULL REFERENCES trip (id) ON DELETE CASCADE,
    position SMALLINT NOT NULL,
    saved_route_id UUID REFERENCES saved_route (id) ON DELETE SET NULL,
    reversed BOOLEAN NOT NULL DEFAULT FALSE,
    customer_id UUID REFERENCES customer (id),
    origin JSONB NOT NULL,
    destination JSONB NOT NULL,
    planned_geometry JSONB NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PLANNED', 'ACTIVE', 'ARRIVED', 'CANCELED')),
    near_origin_since TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    near_destination_since TIMESTAMPTZ,
    arrived_at TIMESTAMPTZ,
    arrived_position JSONB,
    arrived_far BOOLEAN NOT NULL DEFAULT FALSE,
    reached_road BOOLEAN NOT NULL DEFAULT FALSE,
    driver_name VARCHAR(150),
    added_by VARCHAR(150),
    distance_km DOUBLE PRECISION,
    moving_minutes DOUBLE PRECISION,
    measured BOOLEAN NOT NULL DEFAULT FALSE,
    -- How long the route takes in the plan, and when the trip of now arrives (FTW-377)
    planned_minutes DOUBLE PRECISION,
    expected_arrival TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_trip_route_one_active
    ON trip_route (trip_id)
    WHERE status = 'ACTIVE';

-- Another road between the places of a saved route, that a trip showed (FTW-335)
CREATE TABLE IF NOT EXISTS route_way (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id UUID NOT NULL REFERENCES saved_route (id) ON DELETE CASCADE,
    trip_route_id UUID UNIQUE REFERENCES trip_route (id) ON DELETE SET NULL,
    -- Without a name, it waits for the answer of the admin
    name VARCHAR(120),
    geometry JSONB NOT NULL,
    distance_km DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_route_way_route ON route_way (route_id);

-- 8. Customer Share Links (with expiration and revocation)
CREATE TABLE IF NOT EXISTS share_link (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    token VARCHAR(128) NOT NULL UNIQUE,
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('TRIP', 'VEHICLE')),
    trip_id UUID REFERENCES trip (id) ON DELETE CASCADE,
    customer_id UUID REFERENCES customer (id) ON DELETE CASCADE,
    vehicle_id UUID REFERENCES vehicle (id) ON DELETE CASCADE,
    created_by UUID REFERENCES user_profile (id) ON DELETE SET NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT now(), -- null: from before FTW-346, so it shows only the vehicle
    until_route_id UUID REFERENCES trip_route (id) ON DELETE CASCADE, -- a private link that ends on the arrival
    emailed_at TIMESTAMPTZ, -- the last email with the link of a trip
    CHECK (
        (kind = 'TRIP' AND trip_id IS NOT NULL AND vehicle_id IS NULL) OR
        (kind = 'VEHICLE' AND vehicle_id IS NOT NULL AND trip_id IS NULL)
    )
);

-- 9. Alerts (business/operational alerts; active state cached in Redis)
CREATE TABLE IF NOT EXISTS alert (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id UUID NOT NULL REFERENCES vehicle (id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL CHECK (type IN ('SOS', 'OFF_ROUTE', 'OVER_SPEED', 'LOW_BATTERY', 'POWER_CUT', 'NO_SIGNAL', 'ENGINE_ON', 'MOVED', 'ZONE_ENTERED', 'ZONE_LEFT')),
    value VARCHAR(100),
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    closed_at TIMESTAMPTZ,
    lat DOUBLE PRECISION, -- where the vehicle was at the start (FTW-307); an SOS has its place in sos_event
    lon DOUBLE PRECISION,
    position_at TIMESTAMPTZ,
    answered_by VARCHAR(150), -- a copy of the name (FTW-278)
    answer VARCHAR(200),
    phones_rang_at TIMESTAMPTZ, -- the notification on the phones (FTW-120, FTW-354)
    phones_cleared_at TIMESTAMPTZ
);

-- Places of the account with a name, and the vehicles that were in them (FTW-376)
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

-- Domain events are retained until delivered; account_id intentionally has no foreign key.
CREATE TABLE IF NOT EXISTS outbox_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type VARCHAR(50) NOT NULL,
    account_id UUID NOT NULL,
    data JSONB NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at TIMESTAMPTZ,
    failed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_outbox_event_pending
    ON outbox_event (next_attempt_at, occurred_at)
    WHERE sent_at IS NULL AND failed_at IS NULL;

CREATE TABLE IF NOT EXISTS daily_report_claim (
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    report_date DATE NOT NULL,
    PRIMARY KEY (account_id, report_date)
);

-- 10. SOS Events
CREATE TABLE IF NOT EXISTS sos_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_id UUID REFERENCES alert (id) ON DELETE CASCADE,
    vehicle_id UUID NOT NULL REFERENCES vehicle (id) ON DELETE CASCADE,
    client_id UUID,
    source VARCHAR(20) NOT NULL CHECK (source IN ('APP', 'GT06')),
    raised_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    position JSONB,
    published_at TIMESTAMPTZ,
    contact_notified_at TIMESTAMPTZ,
    attended_by UUID REFERENCES user_profile (id) ON DELETE SET NULL,
    attended_at TIMESTAMPTZ,
    attend_note VARCHAR(500),
    escalated BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_sos_event_vehicle_client
    ON sos_event (vehicle_id, client_id) WHERE client_id IS NOT NULL;

-- The phones that ring with an alert: each app has its Firebase installation ID and only one user (FTW-120).
CREATE TABLE IF NOT EXISTS sos_phone (
    id VARCHAR(22) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES user_profile (id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_sos_phone_user ON sos_phone (user_id);

-- FTW-186: Personal account emergency contact notified on SOS.
CREATE TABLE IF NOT EXISTS emergency_contact (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    name VARCHAR(150) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    email VARCHAR(255) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 11. Engine Stop Approval Requests
CREATE TABLE IF NOT EXISTS engine_request (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id UUID NOT NULL REFERENCES vehicle (id),
    reason TEXT NOT NULL,
    requested_by UUID NOT NULL REFERENCES user_profile (id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('WAITING', 'APPROVED', 'REJECTED', 'EXPIRED')),
    answered_by UUID REFERENCES user_profile (id),
    answered_at TIMESTAMPTZ
);

-- 12. Vehicle Commands (operational state; immutable audit is in DynamoDB 5.4)
CREATE TABLE IF NOT EXISTS vehicle_command (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vehicle_id UUID NOT NULL REFERENCES vehicle (id),
    type VARCHAR(30) NOT NULL CHECK (type IN ('ENGINE_STOP', 'ENGINE_RESTORE', 'DOORS_LOCK', 'DOORS_UNLOCK')),
    sent_by UUID NOT NULL REFERENCES user_profile (id),
    reason TEXT NOT NULL,
    speed_at_request NUMERIC(6, 2) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'CONFIRMED', 'REJECTED', 'FAILED', 'CANCELED')),
    engine_request_id UUID UNIQUE REFERENCES engine_request (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    result_at TIMESTAMPTZ
);

-- 13. Payments & Subscriptions (Stripe / PayPal sandbox)
CREATE TABLE IF NOT EXISTS payment (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID NOT NULL REFERENCES account (id),
    kind VARCHAR(30) NOT NULL CHECK (kind IN ('SUBSCRIPTION', 'GPS_PURCHASE', 'GPS_RENT')),
    amount NUMERIC(10, 2) NOT NULL CHECK (amount >= 0),
    currency CHAR(3) NOT NULL DEFAULT 'USD',
    gateway_id VARCHAR(128) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    paid_at TIMESTAMPTZ
);

-- 14. Knowledge Chunks for AI Assistant RAG (pgvector)
CREATE TABLE IF NOT EXISTS knowledge_chunk (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id UUID REFERENCES account (id) ON DELETE CASCADE,
    source VARCHAR(255) NOT NULL,
    text TEXT NOT NULL,
    embedding VECTOR(1536) NOT NULL
);

-- 15. The address of each position already asked to Photon (FTW-306, FTW-366)
CREATE TABLE IF NOT EXISTS address (
    lat NUMERIC(6, 4) NOT NULL,
    lon NUMERIC(7, 4) NOT NULL,
    street TEXT,
    near_place TEXT,
    city TEXT,
    area TEXT,
    province TEXT,
    PRIMARY KEY (lat, lon)
);

-- Indexes on foreign keys and hot query paths
CREATE INDEX IF NOT EXISTS idx_user_profile_account ON user_profile (account_id);
CREATE INDEX IF NOT EXISTS idx_vehicle_account ON vehicle (account_id);
CREATE INDEX IF NOT EXISTS idx_vehicle_driver ON vehicle (driver_id);
CREATE INDEX IF NOT EXISTS idx_vehicle_owner_user ON vehicle_owner (user_id);
CREATE INDEX IF NOT EXISTS idx_saved_route_account ON saved_route (account_id);
CREATE INDEX IF NOT EXISTS idx_trip_vehicle_status ON trip (vehicle_id, status);
CREATE INDEX IF NOT EXISTS idx_trip_route_trip ON trip_route (trip_id, position);
CREATE INDEX IF NOT EXISTS idx_trip_route_customer ON trip_route (customer_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_share_link_trip_customer ON share_link (trip_id, customer_id) WHERE kind = 'TRIP';
CREATE INDEX IF NOT EXISTS idx_share_link_expires ON share_link (expires_at) WHERE revoked = FALSE;
CREATE INDEX IF NOT EXISTS idx_alert_vehicle_open ON alert (vehicle_id, started_at DESC) WHERE closed_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_alert_phones ON alert (started_at) -- each 2 seconds (FTW-354)
    WHERE type IN ('SOS', 'POWER_CUT', 'ENGINE_ON', 'MOVED') AND phones_cleared_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_alert_open_watch_type ON alert (vehicle_id, type)
    WHERE closed_at IS NULL AND type <> 'SOS';
CREATE INDEX IF NOT EXISTS idx_sos_vehicle_raised ON sos_event (vehicle_id, raised_at DESC);
CREATE INDEX IF NOT EXISTS idx_engine_request_vehicle ON engine_request (vehicle_id, status);
CREATE INDEX IF NOT EXISTS idx_vehicle_command_vehicle_created ON vehicle_command (vehicle_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payment_account ON payment (account_id, paid_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_gateway_id ON payment (gateway_id);
CREATE INDEX IF NOT EXISTS idx_knowledge_chunk_account ON knowledge_chunk (account_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_knowledge_chunk_shared ON knowledge_chunk (source) WHERE account_id IS NULL;
CREATE TABLE IF NOT EXISTS event_embedding (
    event_id UUID PRIMARY KEY,
    account_id UUID NOT NULL,
    data JSONB,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    done_at TIMESTAMPTZ,
    failed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_event_embedding_due ON event_embedding (next_attempt_at, event_id)
    WHERE done_at IS NULL AND failed_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_outbox_closed ON outbox_event (occurred_at, id)
    WHERE type = 'AlertClosed';
