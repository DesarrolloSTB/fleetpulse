-- FTW-43 synthetic fixtures. Pass demo_subject with psql -v.
BEGIN;

INSERT INTO account (id, name, plan, status)
VALUES ('f4300000-0000-4000-8000-000000000001', 'FleetPulse Demo', 'FLEET', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email)
VALUES ('f4300000-0000-4000-8000-000000000002', 'f4300000-0000-4000-8000-000000000001',
        :'demo_subject', 'ACCOUNT_ADMIN', 'Demo Fleet Admin', 'fleet-admin@example.invalid')
ON CONFLICT (id) DO UPDATE SET keycloak_id = EXCLUDED.keycloak_id;

INSERT INTO vehicle (id, account_id, plate, model, engine_state, doors_state)
VALUES
    ('f4300000-0000-4000-8000-000000000011', 'f4300000-0000-4000-8000-000000000001',
     'DEMO-001', 'Demo Van', 'ON', 'LOCKED'),
    ('f4300000-0000-4000-8000-000000000012', 'f4300000-0000-4000-8000-000000000001',
     'DEMO-002', 'Demo Pickup', 'OFF', 'LOCKED'),
    ('f4300000-0000-4000-8000-000000000013', 'f4300000-0000-4000-8000-000000000001',
     'DEMO-003', 'Demo Truck', 'OFF', 'LOCKED')
ON CONFLICT (id) DO NOTHING;

INSERT INTO gps_device (vehicle_id, imei, type, ownership, installation_status)
VALUES
    ('f4300000-0000-4000-8000-000000000011', '000000000043001', 'PHONE', 'BOUGHT', 'INSTALLED'),
    ('f4300000-0000-4000-8000-000000000012', '000000000043002', 'COBAN', 'RENTED', 'INSTALLED'),
    ('f4300000-0000-4000-8000-000000000013', '000000000043003', 'OSMAND', 'CUSTOMER', 'PENDING')
ON CONFLICT (vehicle_id) DO NOTHING;

COMMIT;
