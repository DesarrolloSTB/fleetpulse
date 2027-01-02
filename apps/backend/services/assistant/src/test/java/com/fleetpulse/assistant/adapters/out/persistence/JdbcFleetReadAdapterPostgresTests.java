package com.fleetpulse.assistant.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import com.fleetpulse.assistant.domain.mcp.AlertSnapshot;
import com.fleetpulse.assistant.domain.mcp.FleetToolException;
import com.fleetpulse.assistant.domain.mcp.FleetToolException.Reason;
import com.fleetpulse.assistant.domain.mcp.TripSnapshot;
import com.fleetpulse.assistant.domain.mcp.VehicleSnapshot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
class JdbcFleetReadAdapterPostgresTests {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"));

    private static JdbcClient jdbc;

    @BeforeAll
    static void loadSchema() throws Exception {
        var ds = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = JdbcClient.create(ds);
        String schema = Files.readString(Path.of("../../../../infra/db/postgres/schema.sql"));
        // Windows/Kiri may open the mapped localhost port shortly after the container log wait completes.
        java.sql.SQLException lastError = null;
        for (int attempt = 0; attempt < 30; attempt++) {
            try (var connection = ds.getConnection(); var statement = connection.createStatement()) {
                statement.execute(schema);
                return;
            } catch (java.sql.SQLException ex) {
                lastError = ex;
                Thread.sleep(200);
            }
        }
        throw lastError;
    }

    private static final Instant FROM = Instant.parse("2026-12-20T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-23T00:00:00Z");

    private JdbcFleetReadAdapter adapter;
    private FleetMcpToolsUseCase useCase;

    private UUID accountA;
    private UUID accountB;
    private UUID vehicleA1;
    private UUID vehicleA2;
    private UUID vehicleB1;

    @BeforeEach
    void seed() {
        jdbc.sql("TRUNCATE account CASCADE").update();
        adapter = new JdbcFleetReadAdapter(jdbc);
        useCase = new FleetMcpToolsUseCase(adapter);

        accountA = account("BUSINESS", "ACTIVE");
        accountB = account("BUSINESS", "ACTIVE");
        UUID fleetAccount = account("FLEET", "ACTIVE");
        UUID readOnlyAccount = account("BUSINESS", "READ_ONLY");

        UUID adminA = profile(accountA, "admin-a", "ACCOUNT_ADMIN", "admin-a@a.test");
        UUID ownerA = profile(accountA, "owner-a", "VEHICLE_OWNER", "owner-a@a.test");
        UUID driverA = profile(accountA, "driver-a", "DRIVER", "driver-a@a.test");
        UUID otherDriverA = profile(accountA, "other-driver-a", "DRIVER", "other-a@a.test");
        profile(accountB, "admin-b", "ACCOUNT_ADMIN", "admin-b@b.test");
        profile(fleetAccount, "admin-fleet", "ACCOUNT_ADMIN", "admin@fleet.test");
        profile(readOnlyAccount, "admin-readonly", "ACCOUNT_ADMIN", "admin@readonly.test");

        vehicleA1 = vehicle(accountA, "AAA-101", "TRUCK", ownerA, driverA, "ACTIVE");
        device(vehicleA1, "111111111111111", "GT06");
        vehicleA2 = vehicle(accountA, "AAA-102", "CAR", null, otherDriverA, "ACTIVE");
        device(vehicleA2, "222222222222222", "PHONE");
        UUID archivedA = vehicle(accountA, "AAA-ARCH", "CAR", ownerA, driverA, "ARCHIVED");
        device(archivedA, "333333333333333", "GT06");

        // Same plate in Account B to prove plate lookup and lists never cross tenants.
        vehicleB1 = vehicle(accountB, "AAA-101", "BUS", null, null, "ACTIVE");
        device(vehicleB1, "444444444444444", "GT06");
        UUID vehicleB2 = vehicle(accountB, "BBB-201", "TRUCK", null, null, "ACTIVE");
        device(vehicleB2, "555555555555555", "GT06");

        OffsetDateTime inside = OffsetDateTime.parse("2026-12-21T12:00:00Z");
        alert(vehicleA1, "OVER_SPEED", "95", inside);
        alert(vehicleA2, "LOW_BATTERY", "15", inside);
        alert(vehicleB1, "OVER_SPEED", "120", inside);
        alert(vehicleB2, "POWER_CUT", "0", inside);

        UUID customerA = customer(accountA, "Client A");
        UUID customerB = customer(accountB, "Client B");
        tripWithRoute(vehicleA1, "ACTIVE", inside, customerA, "ACTIVE");
        tripWithRoute(vehicleA2, "PLANNED", inside, customerA, "PLANNED");
        tripWithRoute(vehicleB1, "ACTIVE", inside, customerB, "ACTIVE");
        tripWithRoute(vehicleB2, "ENDED", inside, customerB, "ARRIVED");
    }

    @Test
    void isolatesEveryQueryToCallersAccount() {
        List<String> adminRole = List.of("ACCOUNT_ADMIN");

        assertThat(useCase.listVehicles("admin-a", adminRole, 50))
                .extracting(VehicleSnapshot::id)
                .containsExactlyInAnyOrder(vehicleA1, vehicleA2)
                .doesNotContain(vehicleB1);

        VehicleSnapshot aByPlate = useCase.getVehicleStatus("admin-a", adminRole, "aaa-101");
        assertThat(aByPlate.id()).isEqualTo(vehicleA1);
        assertThat(aByPlate.type()).isEqualTo("TRUCK");

        assertThatThrownBy(() -> useCase.getVehicleStatus("admin-a", adminRole, "BBB-201"))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.VEHICLE_NOT_FOUND);

        assertThat(useCase.listAlerts("admin-a", adminRole, FROM, TO, null, 50))
                .extracting(AlertSnapshot::vehicleId)
                .containsExactlyInAnyOrder(vehicleA1, vehicleA2)
                .doesNotContain(vehicleB1);

        assertThat(useCase.listAlerts("admin-a", adminRole, FROM, TO, "OVER_SPEED", 50))
                .extracting(AlertSnapshot::vehicleId)
                .containsExactly(vehicleA1);

        List<TripSnapshot> tripsA = useCase.listTrips("admin-a", adminRole, FROM, TO, null, 50);
        assertThat(tripsA).extracting(TripSnapshot::vehicleId)
                .containsExactlyInAnyOrder(vehicleA1, vehicleA2)
                .doesNotContain(vehicleB1);
        assertThat(tripsA.getFirst().routes()).extracting(r -> r.customerName()).contains("Client A");

        assertThat(useCase.listTrips("admin-a", adminRole, FROM, TO, "ACTIVE", 50))
                .extracting(TripSnapshot::vehicleId)
                .containsExactly(vehicleA1);
    }

    @Test
    void enforcesOwnerAndDriverVisibilityLimitsMatchingRest() {
        List<String> ownerRole = List.of("VEHICLE_OWNER");
        assertThat(useCase.listVehicles("owner-a", ownerRole, 50))
                .extracting(VehicleSnapshot::id)
                .containsExactly(vehicleA1);
        assertThat(useCase.getVehicleStatus("owner-a", ownerRole, "AAA-101").id()).isEqualTo(vehicleA1);
        assertThatThrownBy(() -> useCase.getVehicleStatus("owner-a", ownerRole, "AAA-102"))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.VEHICLE_NOT_FOUND);
        assertThat(useCase.listAlerts("owner-a", ownerRole, FROM, TO, null, 50))
                .extracting(AlertSnapshot::vehicleId)
                .containsExactly(vehicleA1);
        assertThat(useCase.listTrips("owner-a", ownerRole, FROM, TO, null, 50))
                .extracting(TripSnapshot::vehicleId)
                .containsExactly(vehicleA1);

        List<String> driverRole = List.of("DRIVER");
        assertThat(useCase.listVehicles("driver-a", driverRole, 50))
                .extracting(VehicleSnapshot::id)
                .containsExactly(vehicleA1);
        assertThat(useCase.listAlerts("driver-a", driverRole, FROM, TO, null, 50))
                .extracting(AlertSnapshot::vehicleId)
                .containsExactly(vehicleA1);
        assertThat(useCase.listTrips("driver-a", driverRole, FROM, TO, null, 50))
                .extracting(TripSnapshot::vehicleId)
                .containsExactly(vehicleA1);

        assertThat(useCase.listVehicles("other-driver-a", driverRole, 50))
                .extracting(VehicleSnapshot::id)
                .containsExactly(vehicleA2);
    }

    @Test
    void enforcesBusinessPlanActiveStatusAndRoleInDatabaseFlow() {
        assertThatThrownBy(() -> useCase.listVehicles("admin-fleet", List.of("ACCOUNT_ADMIN"), 50))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.BUSINESS_PLAN_REQUIRED);

        assertThatThrownBy(() -> useCase.listVehicles("admin-readonly", List.of("ACCOUNT_ADMIN"), 50))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.ACCOUNT_NOT_ACTIVE);

        assertThatThrownBy(() -> useCase.listVehicles("admin-a", List.of("SCHEDULER"), 50))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.UNAUTHORIZED_ROLE);
    }

    private UUID account(String plan, String status) {
        return jdbc.sql("INSERT INTO account(name, plan, status) VALUES ('Test', ?, ?) RETURNING id")
                .params(plan, status)
                .query(UUID.class)
                .single();
    }

    private UUID profile(UUID accountId, String keycloakId, String role, String email) {
        return jdbc.sql("""
                INSERT INTO user_profile(account_id, keycloak_id, role, name, email)
                VALUES (?, ?, ?, 'User', ?) RETURNING id
                """)
                .params(accountId, keycloakId, role, email)
                .query(UUID.class)
                .single();
    }

    private UUID vehicle(UUID accountId, String plate, String type, UUID ownerId, UUID driverId, String state) {
        OffsetDateTime archivedAt = "ARCHIVED".equals(state) ? OffsetDateTime.parse("2026-12-21T00:00:00Z") : null;
        UUID id = jdbc.sql("""
                INSERT INTO vehicle(account_id, plate, type, model, driver_id, engine_state, doors_state, state, archived_at)
                VALUES (?, ?, ?, 'Model', ?, 'OFF', 'LOCKED', ?, ?) RETURNING id
                """)
                .params(accountId, plate, type, driverId, state, archivedAt)
                .query(UUID.class)
                .single();
        if (ownerId != null) {
            jdbc.sql("INSERT INTO vehicle_owner VALUES (?, ?)").params(id, ownerId).update();
        }
        return id;
    }

    private void device(UUID vehicleId, String imei, String type) {
        jdbc.sql("INSERT INTO gps_device(vehicle_id, imei, type, installation_status) VALUES (?, ?, ?, 'INSTALLED')")
                .params(vehicleId, imei, type)
                .update();
    }

    private void alert(UUID vehicleId, String type, String value, OffsetDateTime startedAt) {
        jdbc.sql("INSERT INTO alert(vehicle_id, type, value, started_at) VALUES (?, ?, ?, ?)")
                .params(vehicleId, type, value, startedAt)
                .update();
    }

    private UUID customer(UUID accountId, String name) {
        return jdbc.sql("INSERT INTO customer(account_id, name) VALUES (?, ?) RETURNING id")
                .params(accountId, name)
                .query(UUID.class)
                .single();
    }

    private void tripWithRoute(UUID vehicleId, String status, OffsetDateTime createdAt, UUID customerId, String routeStatus) {
        UUID tripId = jdbc.sql("INSERT INTO trip(vehicle_id, status, created_at) VALUES (?, ?, ?) RETURNING id")
                .params(vehicleId, status, createdAt)
                .query(UUID.class)
                .single();
        String place = "{\"lat\":-0.22,\"lon\":-78.49,\"label\":\"Quito\"}";
        String geom = "{\"type\":\"LineString\",\"coordinates\":[[-78.49,-0.22],[-78.48,-0.21]]}";
        jdbc.sql("""
                INSERT INTO trip_route(trip_id, position, customer_id, origin, destination, planned_geometry, status)
                VALUES (?, 1, ?, CAST(? AS jsonb), CAST(? AS jsonb), CAST(? AS jsonb), ?)
                """)
                .params(tripId, customerId, place, place, geom, routeStatus)
                .update();
    }
}
