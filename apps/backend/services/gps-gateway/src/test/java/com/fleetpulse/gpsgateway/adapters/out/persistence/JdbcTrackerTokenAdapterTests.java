package com.fleetpulse.gpsgateway.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

@Testcontainers(disabledWithoutDocker = true)
class JdbcTrackerTokenAdapterTests {
    private static final String DEVICE_ID = "000000000000001";
    private static final String TOKEN = "secret-token";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("fleetpulse")
            .withCopyFileToContainer(
                    MountableFile.forHostPath(schemaSql()), "/docker-entrypoint-initdb.d/10-schema.sql");

    private JdbcClient jdbc;
    private JdbcTrackerTokenAdapter adapter;
    private UUID account;
    private UUID vehicle;
    private UUID driver;
    private UUID device;

    @BeforeEach
    void seed() throws Exception {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.sql("DELETE FROM phone_tracker_link").update();
        jdbc.sql("DELETE FROM gps_device").update();
        jdbc.sql("DELETE FROM vehicle").update();
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        account = UUID.randomUUID();
        driver = UUID.randomUUID();
        vehicle = UUID.randomUUID();
        device = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'A', 'FLEET', 'ACTIVE')")
                .param(account).update();
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email)
                VALUES (?, ?, 'driver-a', 'DRIVER', 'Driver', 'driver@example.test')
                """).params(driver, account).update();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, driver_id, plate, type, model, engine_state, doors_state)
                VALUES (?, ?, ?, 'P-001', 'CAR', 'Model', 'OFF', 'LOCKED')
                """).params(vehicle, account, driver).update();
        jdbc.sql("""
                INSERT INTO gps_device (id, vehicle_id, imei, type, installation_status)
                VALUES (?, ?, ?, 'PHONE', 'INSTALLED')
                """).params(device, vehicle, DEVICE_ID).update();
        jdbc.sql("INSERT INTO phone_tracker_link (device_id, linked_by, token_digest) VALUES (?, ?, ?)")
                .params(device, driver, sha256(TOKEN)).update();
        adapter = new JdbcTrackerTokenAdapter(jdbc);
    }

    @Test
    void validTokenReturnsTheVehicle() {
        assertThat(adapter.findDevice(DEVICE_ID, TOKEN))
                .contains(new DeviceIdentity(vehicle, account, Plan.FLEET, "PHONE"));
    }

    @Test
    void thePhoneOfAVehicleWithGpsIsABackup() {
        jdbc.sql("""
                INSERT INTO gps_device (vehicle_id, imei, type, installation_status)
                VALUES (?, '350000000000001', 'GT06', 'INSTALLED')
                """).param(vehicle).update();

        assertThat(adapter.findDevice(DEVICE_ID, TOKEN))
                .contains(new DeviceIdentity(vehicle, account, Plan.FLEET, "PHONE", true));
    }

    @Test
    void wrongTokenIsEmpty() {
        assertThat(adapter.findDevice(DEVICE_ID, "wrong-token")).isEmpty();
    }

    @Test
    void missingTokenIsEmpty() {
        assertThat(adapter.findDevice(DEVICE_ID, null)).isEmpty();
        assertThat(adapter.findDevice(DEVICE_ID, "   ")).isEmpty();
    }

    @Test
    void revokedLinkIsEmpty() {
        jdbc.sql("UPDATE phone_tracker_link SET token_digest = NULL").update();

        assertThat(adapter.findDevice(DEVICE_ID, TOKEN)).isEmpty();
    }

    @Test
    void reassignedVehicleIsEmpty() {
        UUID driverB = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email)
                SELECT ?, account_id, 'driver-b', 'DRIVER', 'Driver B', 'driver-b@example.test'
                FROM vehicle WHERE id = ?
                """).params(driverB, vehicle).update();

        jdbc.sql("UPDATE vehicle SET driver_id = ? WHERE id = ?").params(driverB, vehicle).update();
        assertThat(jdbc.sql("SELECT token_digest IS NULL FROM phone_tracker_link WHERE device_id = ?")
                .param(device).query(Boolean.class).single()).isTrue();

        assertThat(adapter.findDevice(DEVICE_ID, TOKEN)).isEmpty();
    }

    @Test
    void rejectsArchivedVehicleToken() {
        jdbc.sql("UPDATE vehicle SET state = 'ARCHIVED', archived_at = NOW() WHERE id = ?").param(vehicle).update();
        assertThat(adapter.findDevice(DEVICE_ID, TOKEN)).isEmpty();
    }

    private static byte[] sha256(String token) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
    }

    private static Path schemaSql() {
        String configured = System.getProperty("fleetpulse.schema-sql");
        Path path = configured != null
                ? Path.of(configured)
                : Path.of("..", "..", "..", "..", "infra", "db", "postgres", "schema.sql");
        if (!Files.isRegularFile(path)) {
            throw new IllegalStateException("PostgreSQL schema not found: " + path.toAbsolutePath());
        }
        return path;
    }
}
