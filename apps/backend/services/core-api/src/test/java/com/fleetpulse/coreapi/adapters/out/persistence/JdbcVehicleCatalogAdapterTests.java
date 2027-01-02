package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

public class JdbcVehicleCatalogAdapterTests {
    private EmbeddedDatabase database;
    private JdbcVehicleCatalogAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        seedVehicles(jdbc);
        adapter = new JdbcVehicleCatalogAdapter(jdbc);
    }

    public static void seedVehicles(JdbcClient jdbc) {
        jdbc.sql("CREATE TABLE user_profile (id UUID, account_id INT, keycloak_id VARCHAR, role VARCHAR, name VARCHAR, phone VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE vehicle (id UUID, account_id INT, plate VARCHAR, type VARCHAR, model VARCHAR,
                                      driver_id UUID,
                                      watch BOOLEAN, watch_since TIMESTAMP WITH TIME ZONE, speed_limit SMALLINT,
                                      state VARCHAR DEFAULT 'ACTIVE', archived_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("CREATE TABLE vehicle_owner (vehicle_id UUID, user_id UUID, PRIMARY KEY (vehicle_id, user_id))").update();
        jdbc.sql("CREATE TABLE zone (id UUID, name VARCHAR, radius INT)").update();
        jdbc.sql("""
                CREATE TABLE zone_visit (id UUID, zone_id UUID, vehicle_id UUID, confirmed BOOLEAN,
                                         entered_at TIMESTAMP WITH TIME ZONE, left_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                CREATE TABLE gps_device (vehicle_id UUID, imei VARCHAR, type VARCHAR,
                                         installation_status VARCHAR)
                """).update();

        UUID admin = UUID.randomUUID();
        UUID driver = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        insertProfile(jdbc, admin, "admin-a", "ACCOUNT_ADMIN", "Admin", null);
        insertProfile(jdbc, driver, "driver-a", "DRIVER", "Carlos", "+593991112222");
        insertProfile(jdbc, owner, "owner-a", "VEHICLE_OWNER", "Owner", null);
        insertVehicle(jdbc, 1, "A-001", driver, owner);
        insertVehicle(jdbc, 1, "A-002", null, null);
        insertVehicle(jdbc, 2, "B-001", driver, owner);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void adminOnlySeesVehiclesInTheirAccount() {
        assertThat(adapter.findVisibleTo("admin-a")).extracting(VehicleSummary::plate)
                .containsExactly("A-001", "A-002");
    }

    @Test
    void driverAndOwnerOnlySeeAssignedVehiclesInTheirAccount() {
        assertThat(adapter.findVisibleTo("driver-a")).extracting(VehicleSummary::plate)
                .containsExactly("A-001");
        List<VehicleSummary> ownerVehicles = adapter.findVisibleTo("owner-a");
        assertThat(ownerVehicles).extracting(VehicleSummary::plate).containsExactly("A-001");
        assertThat(ownerVehicles.getFirst().driverName()).isEqualTo("Carlos");
        assertThat(ownerVehicles.getFirst().driverPhone()).isEqualTo("+593991112222");
    }

    @Test
    void adminSeesDriverNameAndPhoneOnAssignedVehicles() {
        List<VehicleSummary> vehicles = adapter.findVisibleTo("admin-a");
        assertThat(vehicles.get(0).driverName()).isEqualTo("Carlos");
        assertThat(vehicles.get(0).driverPhone()).isEqualTo("+593991112222");
        assertThat(vehicles.get(1).driverName()).isNull();
        assertThat(vehicles.get(1).driverPhone()).isNull();
    }

    @Test
    void unknownSubjectSeesNoVehicles() {
        assertThat(adapter.findVisibleTo("unknown")).isEmpty();
    }

    @Test
    void findVisibleByIdReturnsOnlyWhenVisibleToCaller() {
        VehicleSummary a001 = adapter.findVisibleTo("admin-a").stream()
                .filter(v -> "A-001".equals(v.plate())).findFirst().orElseThrow();
        VehicleSummary a002 = adapter.findVisibleTo("admin-a").stream()
                .filter(v -> "A-002".equals(v.plate())).findFirst().orElseThrow();

        assertThat(adapter.findVisibleById("admin-a", a002.id())).contains(a002);
        assertThat(adapter.findVisibleById("driver-a", a001.id())).contains(a001);
        assertThat(adapter.findVisibleById("driver-a", a002.id())).isEmpty();
        assertThat(adapter.findVisibleById("driver-a", UUID.randomUUID())).isEmpty();
    }

    private static void insertProfile(JdbcClient jdbc, UUID id, String subject, String role, String name, String phone) {
        jdbc.sql("INSERT INTO user_profile VALUES (?, 1, ?, ?, ?, ?)")
                .param(id).param(subject).param(role).param(name).param(phone).update();
    }

    private static void insertVehicle(JdbcClient jdbc, int account, String plate, UUID driver, UUID owner) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO vehicle (id, account_id, plate, type, model, driver_id, watch, speed_limit) VALUES (?, ?, ?, 'TRUCK', 'Demo', ?, FALSE, NULL)")
                .param(id).param(account).param(plate).param(driver).update();
        if (owner != null) {
            jdbc.sql("INSERT INTO vehicle_owner VALUES (?, ?)").params(id, owner).update();
        }
        jdbc.sql("INSERT INTO gps_device VALUES (?, ?, 'PHONE', 'INSTALLED')")
                .param(id).param(plate).update();
    }
}
