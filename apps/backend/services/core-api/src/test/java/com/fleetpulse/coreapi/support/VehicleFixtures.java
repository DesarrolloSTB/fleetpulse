package com.fleetpulse.coreapi.support;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * FTW-55: test rows that respect the real PostgreSQL schema (foreign keys, NOT NULL and CHECK
 * constraints). The H2 tests use a simplified copy of the tables; these rows would be rejected
 * if the adapter or the schema drifted apart.
 *
 * <p>Account A has two vehicles (A-001 with driver and owner, A-002 without them) and one vehicle
 * with no GPS device (A-003). Account B has B-001. Subjects: admin-a, driver-a, owner-a, admin-b.
 */
public final class VehicleFixtures {

    public final UUID accountA = UUID.randomUUID();
    public final UUID accountB = UUID.randomUUID();
    public final UUID adminA = UUID.randomUUID();
    public final UUID driverA = UUID.randomUUID();
    public final UUID ownerA = UUID.randomUUID();
    public final UUID adminB = UUID.randomUUID();
    public final UUID vehicleA1 = UUID.randomUUID();
    public final UUID vehicleA2 = UUID.randomUUID();
    public final UUID vehicleA3 = UUID.randomUUID();
    public final UUID vehicleB1 = UUID.randomUUID();

    private final JdbcClient jdbc;

    private VehicleFixtures(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Deletes previous rows and inserts the two accounts described above. */
    public static VehicleFixtures seed(JdbcClient jdbc) {
        jdbc.sql("TRUNCATE account CASCADE").update();
        VehicleFixtures f = new VehicleFixtures(jdbc);
        f.account(f.accountA, "Account A");
        f.account(f.accountB, "Account B");
        f.profile(f.adminA, f.accountA, "admin-a", "ACCOUNT_ADMIN", null, true);
        f.profile(f.driverA, f.accountA, "driver-a", "DRIVER", "+593991112222", false);
        f.profile(f.ownerA, f.accountA, "owner-a", "VEHICLE_OWNER", null, false);
        f.profile(f.adminB, f.accountB, "admin-b", "ACCOUNT_ADMIN", null, true);
        // Inserted out of order on purpose: the adapter must sort by plate.
        f.vehicle(f.vehicleA2, f.accountA, "A-002", "PICKUP", "D-Max", null, null);
        f.vehicle(f.vehicleA1, f.accountA, "A-001", "PICKUP", "Hilux", f.driverA, f.ownerA);
        f.vehicle(f.vehicleA3, f.accountA, "A-003", "TRUCK", "Without GPS", f.driverA, f.ownerA);
        f.vehicle(f.vehicleB1, f.accountB, "B-001", "TRUCK", "NPR", null, null);
        f.device(f.vehicleA1, "350000000000001", "PHONE", "INSTALLED");
        f.device(f.vehicleA2, "350000000000002", "GT06", "PENDING");
        f.device(f.vehicleB1, "350000000000003", "OSMAND", "INSTALLED");
        return f;
    }

    private void account(UUID id, String name) {
        jdbc.sql("""
                INSERT INTO account (id, name, plan, status, phone_vehicles, gps_vehicles)
                VALUES (?, ?, 'FLEET', 'ACTIVE', 0, 25)
                """)
                .param(id).param(name).update();
    }

    private void profile(UUID id, UUID account, String subject, String role, String phone, boolean mainAdmin) {
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email, phone, is_main_admin)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .param(id).param(account).param(subject).param(role)
                .param(subject).param(subject + "@example.invalid").param(phone).param(mainAdmin).update();
    }

    private void vehicle(UUID id, UUID account, String plate, String type, String model, UUID driver, UUID owner) {
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, driver_id, plate, type, model, engine_state, doors_state)
                VALUES (?, ?, ?, ?, ?, ?, 'OFF', 'LOCKED')
                """)
                .param(id).param(account).param(driver).param(plate).param(type).param(model).update();
        if (owner != null) {
            jdbc.sql("INSERT INTO vehicle_owner (vehicle_id, user_id) VALUES (?, ?)").params(id, owner).update();
        }
    }

    private void device(UUID vehicle, String imei, String type, String status) {
        jdbc.sql("""
                INSERT INTO gps_device (vehicle_id, imei, type, installation_status)
                VALUES (?, ?, ?, ?)
                """)
                .param(vehicle).param(imei).param(type).param(status).update();
    }
}
