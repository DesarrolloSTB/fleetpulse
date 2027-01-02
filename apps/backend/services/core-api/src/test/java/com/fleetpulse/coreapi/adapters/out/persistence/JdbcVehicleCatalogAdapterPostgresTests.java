package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * FTW-55: the PostgreSQL adapter against a real PostgreSQL 16 with the real schema.
 *
 * <p>JdbcVehicleCatalogAdapterTests keeps the fast H2 version. This class proves the same SQL on
 * the engine QA and PROD use. It is skipped when Docker is not running.
 */
@Testcontainers(disabledWithoutDocker = true)
class JdbcVehicleCatalogAdapterPostgresTests {

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private static JdbcClient jdbc;
    private static DriverManagerDataSource dataSource;
    private JdbcVehicleCatalogAdapter adapter;
    private VehicleFixtures fixtures;

    @BeforeAll
    static void connect() {
        dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = JdbcClient.create(dataSource);
    }

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
        adapter = new JdbcVehicleCatalogAdapter(jdbc);
    }

    @Test
    void adminSeesEveryVehicleWithGpsInTheirAccountSortedByPlate() {
        List<VehicleSummary> vehicles = adapter.findVisibleTo("admin-a");

        assertThat(vehicles).extracting(VehicleSummary::plate).containsExactly("A-001", "A-002");
    }

    @Test
    void mapsEveryColumnToTheDomainRecord() {
        VehicleSummary first = adapter.findVisibleTo("admin-a").getFirst();

        assertThat(first).isEqualTo(new VehicleSummary(
                fixtures.vehicleA1, "A-001", VehicleType.PICKUP, "Hilux", fixtures.driverA,
                "driver-a", "+593991112222", List.of(fixtures.ownerA),
                new GpsDeviceInfo("350000000000001", "PHONE", "INSTALLED")));
    }

    @Test
    void vehicleWithoutDriverOrOwnerHasNobody() {
        VehicleSummary second = adapter.findVisibleTo("admin-a").get(1);

        assertThat(second.plate()).isEqualTo("A-002");
        assertThat(second.driverId()).isNull();
        assertThat(second.ownerIds()).isEmpty();
    }

    @Test
    void driverAndOwnerOnlySeeTheirAssignedVehicles() {
        assertThat(adapter.findVisibleTo("driver-a")).extracting(VehicleSummary::plate).containsExactly("A-001");
        assertThat(adapter.findVisibleTo("owner-a")).extracting(VehicleSummary::plate).containsExactly("A-001");
    }

    @Test
    void anAccountNeverSeesVehiclesOfAnotherAccount() {
        assertThat(adapter.findVisibleTo("admin-b")).extracting(VehicleSummary::plate).containsExactly("B-001");
    }

    @Test
    void unknownSubjectSeesNoVehicles() {
        assertThat(adapter.findVisibleTo("unknown")).isEmpty();
    }

    @Test
    void realSchemaRejectsADeviceTypeTheDomainDoesNotKnow() {
        // H2 test tables have no CHECK constraints; the real schema does.
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO gps_device (vehicle_id, imei, type, installation_status)
                VALUES (?, '350000000000099', 'UNKNOWN', 'INSTALLED')
                """).param(fixtures.vehicleA3).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void realSchemaRejectsAVehicleOfAMissingAccount() {
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO vehicle (account_id, plate, type, model, engine_state, doors_state)
                VALUES (?, 'X-001', 'TRUCK', 'Ghost', 'OFF', 'LOCKED')
                """).param(UUID.randomUUID()).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void vehicleSettingsHaveDefaultsAndSpeedLimitBounds() {
        var settings = jdbc.sql("SELECT watch, watch_armed, speed_limit FROM vehicle WHERE id = ?")
                .param(fixtures.vehicleA2)
                .query((rs, rowNum) -> new Object[] {
                    rs.getBoolean("watch"), rs.getBoolean("watch_armed"), rs.getObject("speed_limit")
                }).single();

        assertThat(settings[0]).isEqualTo(false);
        assertThat(settings[1]).isEqualTo(false);
        assertThat(settings[2]).isNull();
        assertThatThrownBy(() -> jdbc.sql("UPDATE vehicle SET speed_limit = 201 WHERE id = ?")
                .param(fixtures.vehicleA2).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.sql("UPDATE vehicle SET speed_limit = 0 WHERE id = ?")
                .param(fixtures.vehicleA2).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void upgradeCanRunMoreThanOnceAndCreatesPartialUniqueAlertIndex() {
        Path migration = FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-197.sql");
        jdbc.sql("DROP INDEX IF EXISTS uk_alert_open_watch_type").update();
        jdbc.sql("ALTER TABLE vehicle DROP COLUMN IF EXISTS watch").update();
        jdbc.sql("ALTER TABLE vehicle DROP COLUMN IF EXISTS watch_armed").update();
        jdbc.sql("ALTER TABLE vehicle DROP COLUMN IF EXISTS speed_limit").update();
        var upgrade = new ResourceDatabasePopulator(new FileSystemResource(migration));
        upgrade.execute(dataSource);
        upgrade.execute(dataSource);

        for (String type : List.of("NO_SIGNAL", "ENGINE_ON", "OVER_SPEED")) {
            jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, ?)").params(fixtures.vehicleA1, type).update();
            assertThatThrownBy(() -> jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, ?)")
                    .params(fixtures.vehicleA1, type).update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
        jdbc.sql("""
                INSERT INTO alert (vehicle_id, type) VALUES (?, 'LOW_BATTERY')
                """).param(fixtures.vehicleA1).update();
        jdbc.sql("""
                INSERT INTO alert (vehicle_id, type) VALUES (?, 'LOW_BATTERY')
                """).param(fixtures.vehicleA1).update();
        jdbc.sql("""
                INSERT INTO alert (vehicle_id, type, closed_at) VALUES (?, 'OVER_SPEED', NOW())
                """).param(fixtures.vehicleA1).update();
    }
}
