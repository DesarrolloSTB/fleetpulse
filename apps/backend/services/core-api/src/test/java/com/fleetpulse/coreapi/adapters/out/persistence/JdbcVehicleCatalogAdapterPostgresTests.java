package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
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
    private JdbcVehicleCatalogAdapter adapter;
    private VehicleFixtures fixtures;

    @BeforeAll
    static void connect() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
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
                "driver-a", "+593991112222", fixtures.ownerA,
                new GpsDeviceInfo("350000000000001", "PHONE", "INSTALLED")));
    }

    @Test
    void vehicleWithoutDriverOrOwnerKeepsNullIds() {
        VehicleSummary second = adapter.findVisibleTo("admin-a").get(1);

        assertThat(second.plate()).isEqualTo("A-002");
        assertThat(second.driverId()).isNull();
        assertThat(second.ownerId()).isNull();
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
}
