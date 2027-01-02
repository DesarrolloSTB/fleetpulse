package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The GPS of the truck and the phone of the driver on the same vehicle (FTW-289). */
@Testcontainers(disabledWithoutDocker = true)
class BackupPhonePostgresTests {
    private static final String GPS_IMEI = "350000000000002";
    private static final byte[] DIGEST = new byte[32];

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcPhoneLinkAdapter phones;
    private JdbcVehicleRegistryAdapter registry;

    @BeforeEach
    void seed() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        phones = new JdbcPhoneLinkAdapter(jdbc);
        registry = new JdbcVehicleRegistryAdapter(jdbc);
    }

    @Test
    void linkingAndUnlinkingAPhoneKeepsTheGps() {
        String phone = phones.link("admin-a", fixtures.vehicleA2, DIGEST).orElseThrow();
        assertThat(devices(fixtures.vehicleA2)).containsExactly("GT06 " + GPS_IMEI, "PHONE " + phone);

        String other = phones.link("admin-a", fixtures.vehicleA2, DIGEST).orElseThrow();
        assertThat(devices(fixtures.vehicleA2)).containsExactly("GT06 " + GPS_IMEI, "PHONE " + other);

        phones.unlink("admin-a", fixtures.vehicleA2, other);
        assertThat(devices(fixtures.vehicleA2)).contains("GT06 " + GPS_IMEI);
    }

    @Test
    void theListShowsTheVehicleOnceWithItsGps() {
        phones.link("admin-a", fixtures.vehicleA2, DIGEST);

        var vehicles = new JdbcVehicleCatalogAdapter(jdbc).findVisibleTo("admin-a");

        assertThat(vehicles).filteredOn(vehicle -> vehicle.id().equals(fixtures.vehicleA2)).singleElement()
                .satisfies(vehicle -> assertThat(vehicle.device().imei()).isEqualTo(GPS_IMEI));
        assertThat(vehicles).filteredOn(vehicle -> vehicle.id().equals(fixtures.vehicleA1)).singleElement()
                .satisfies(vehicle -> assertThat(vehicle.device().type()).isEqualTo("PHONE"));
    }

    @Test
    void aNewGpsKeepsThePhoneAsBackupAndChoosingPhoneRemovesTheGps() {
        String phone = phones.link("admin-a", fixtures.vehicleA1, DIGEST).orElseThrow();

        registry.update(fixtures.accountA, fixtures.vehicleA1, vehicle("350000000000099", "GT06"));
        assertThat(devices(fixtures.vehicleA1)).containsExactly("GT06 350000000000099", "PHONE " + phone);

        registry.update(fixtures.accountA, fixtures.vehicleA1, vehicle(null, "PHONE"));
        assertThat(devices(fixtures.vehicleA1)).containsExactly("PHONE " + phone);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM phone_tracker_link").query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void theUpgradeOfAnOldDatabaseKeepsItsDevicesAndCanRunTwice() throws IOException {
        jdbc.sql("DROP INDEX idx_gps_device_gps").update();
        jdbc.sql("DROP INDEX idx_gps_device_phone").update();
        jdbc.sql("ALTER TABLE gps_device ADD UNIQUE (vehicle_id)").update();
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-289.sql"));

        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update();

        assertThat(devices(fixtures.vehicleA2)).containsExactly("GT06 " + GPS_IMEI);
        assertThat(phones.link("admin-a", fixtures.vehicleA2, DIGEST)).isPresent();
        assertThat(devices(fixtures.vehicleA2)).hasSize(2);
    }

    private static NewVehicle vehicle(String imei, String type) {
        return new NewVehicle("A-001", VehicleType.PICKUP, "Hilux", null, List.of(), imei, type);
    }

    private List<String> devices(UUID vehicle) {
        return jdbc.sql("SELECT type || ' ' || imei FROM gps_device WHERE vehicle_id = ? ORDER BY type")
                .param(vehicle).query(String.class).list();
    }
}
