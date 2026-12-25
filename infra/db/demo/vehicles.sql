-- FTW-43 synthetic fixtures. Pass demo_subject with psql -v.
BEGIN;

INSERT INTO account (id, name, plan, status, phone_vehicles, gps_vehicles)
VALUES ('f4300000-0000-4000-8000-000000000001', 'FleetPulse Demo', 'FLEET', 'ACTIVE', 5, 5)
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email, is_main_admin)
VALUES ('f4300000-0000-4000-8000-000000000002', 'f4300000-0000-4000-8000-000000000001',
        :'demo_subject', 'ACCOUNT_ADMIN', 'Demo Fleet Admin', 'fleet-admin@example.invalid', TRUE)
ON CONFLICT (id) DO UPDATE SET keycloak_id = EXCLUDED.keycloak_id, is_main_admin = TRUE;

INSERT INTO vehicle (id, account_id, plate, type, model, engine_state, doors_state)
VALUES
    ('f4300000-0000-4000-8000-000000000011', 'f4300000-0000-4000-8000-000000000001',
     'DEMO-001', 'TRUCK', 'Demo Van', 'ON', 'LOCKED'),
    ('f4300000-0000-4000-8000-000000000012', 'f4300000-0000-4000-8000-000000000001',
     'DEMO-002', 'PICKUP', 'Demo Pickup', 'OFF', 'LOCKED'),
    ('f4300000-0000-4000-8000-000000000013', 'f4300000-0000-4000-8000-000000000001',
     'DEMO-003', 'TRUCK', 'Demo Truck', 'OFF', 'LOCKED')
ON CONFLICT (id) DO NOTHING;

INSERT INTO gps_device (vehicle_id, imei, type, installation_status)
VALUES
    ('f4300000-0000-4000-8000-000000000011', '000000000043001', 'PHONE', 'INSTALLED'),
    ('f4300000-0000-4000-8000-000000000012', '000000000043002', 'GT06', 'INSTALLED'),
    ('f4300000-0000-4000-8000-000000000013', '000000000043003', 'OSMAND', 'PENDING')
ON CONFLICT (vehicle_id) WHERE type <> 'PHONE' DO NOTHING;

COMMIT;
