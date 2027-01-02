package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class ArchiveVehiclePostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void upgradeScriptIsIdempotentAndArchiveRevokesLinksFreesImeiAndRestores() throws IOException {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);

        Path upgrade = FleetPulseContainers.schemaSql().getParent().resolve("upgrade-ftw-203.sql");
        String sql = Files.readString(upgrade);
        jdbc.sql(sql).update();
        jdbc.sql(sql).update();

        var shareLinks = new JdbcShareLinkAdapter(jdbc);
        var registry = new JdbcVehicleRegistryAdapter(jdbc, shareLinks);
        var catalog = new JdbcVehicleCatalogAdapter(jdbc);
        var users = new JdbcUserDirectoryAdapter(jdbc, shareLinks);

        // Seed an admin share link and a phone tracker link on vehicleA2 (GT06 IMEI 350000000000002)
        shareLinks.save(f.vehicleA2, "adm-v2-tok", Instant.now().plus(1, ChronoUnit.HOURS), f.adminA, null);
        shareLinks.save(f.vehicleA1, "adm-v1-tok", Instant.now().plus(1, ChronoUnit.HOURS), f.adminA, null);
        jdbc.sql("INSERT INTO phone_tracker_link (device_id, linked_by, token_digest) SELECT id, ?, digest('tok', 'sha256') FROM gps_device WHERE vehicle_id = ?")
                .params(f.driverA, f.vehicleA1).update();

        // Active trip blocks archive
        jdbc.sql("INSERT INTO trip (vehicle_id, status) VALUES (?, 'PLANNED')").param(f.vehicleA1).update();
        assertThat(registry.hasBlockingTrips(f.vehicleA1)).isTrue();

        // Archive vehicleA2 (no trips): revokes admin link, frees IMEI, excludes from counts and active list
        assertThat(registry.archive(f.accountA, f.vehicleA2)).isTrue();
        assertThat(registry.archive(f.accountA, f.vehicleA2)).isFalse();
        assertThat(shareLinks.findByToken("adm-v2-tok").orElseThrow().revoked()).isTrue();
        assertThat(registry.plateExistsInAccount(f.accountA, "A-002", null)).isTrue();
        assertThat(registry.imeiExists("350000000000002", null)).isFalse();
        assertThat(registry.countByAccount(f.accountA)).isEqualTo(2); // A-001 and A-003
        assertThat(catalog.findVisibleTo("admin-a", VehicleState.ACTIVE)).hasSize(1);
        assertThat(catalog.findVisibleTo("admin-a", VehicleState.ARCHIVED)).singleElement()
                .satisfies(v -> assertThat(v.id()).isEqualTo(f.vehicleA2));

        // Another vehicle can now reuse IMEI 350000000000002
        var created = registry.save(f.accountA, new NewVehicle(
                "A-004", VehicleType.TRUCK, "Hino", null, List.of(), "350000000000002", "GT06"));
        assertThat(created.device().imei()).isEqualTo("350000000000002");

        // Archived vehicle cannot be assigned to a user
        assertThat(users.vehiclesBelongTo(List.of(f.vehicleA2), f.accountA)).isFalse();

        // End trip on A-001, archive it, verify phone token cleared
        jdbc.sql("UPDATE trip SET status = 'ENDED' WHERE vehicle_id = ?").param(f.vehicleA1).update();
        assertThat(registry.hasBlockingTrips(f.vehicleA1)).isFalse();
        assertThat(registry.archive(f.accountA, f.vehicleA1)).isTrue();
        assertThat(jdbc.sql("SELECT token_digest IS NULL FROM phone_tracker_link l JOIN gps_device d ON d.id = l.device_id WHERE d.vehicle_id = ?")
                .param(f.vehicleA1).query(Boolean.class).single()).isTrue();

        // Restore A-002: returns ACTIVE without driver, owner, or IMEI
        var restored = registry.restore(f.accountA, f.vehicleA2).orElseThrow();
        assertThat(restored.state()).isEqualTo(VehicleState.ACTIVE);
        assertThat(restored.driverId()).isNull();
        assertThat(restored.ownerIds()).isEmpty();
        assertThat(restored.device().imei()).isNull();
        assertThat(registry.restore(f.accountA, f.vehicleA2)).isEmpty();

        // Constraint check: archived_at cannot be null when ARCHIVED
        assertThatThrownBy(() -> jdbc.sql("UPDATE vehicle SET state = 'ARCHIVED', archived_at = NULL WHERE id = ?")
                .param(f.vehicleA2).update()).isInstanceOf(Exception.class);
    }

    @Test
    void archiveClosesTheOpenAlertsOfThatVehicleAndKeepsThemInTheHistory() {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);
        var registry = new JdbcVehicleRegistryAdapter(jdbc);
        var alerts = new JdbcAlertAdapter(jdbc, event -> { });
        for (UUID vehicle : List.of(f.vehicleA1, f.vehicleA2)) {
            jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, 'NO_SIGNAL')").param(vehicle).update();
        }

        assertThat(registry.archive(f.accountA, f.vehicleA2)).isTrue();

        assertThat(alerts.findVisible("admin-a", true)).extracting(Alert::vehicleId).containsExactly(f.vehicleA1);
        assertThat(alerts.findVisible("admin-a", false)).filteredOn(alert -> alert.vehicleId().equals(f.vehicleA2))
                .singleElement().satisfies(alert -> assertThat(alert.closedAt()).isNotNull());
    }

    @Test
    void anSosStaysOpenUntilAnAdminAttendsIt() {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);
        var registry = new JdbcVehicleRegistryAdapter(jdbc);
        var sos = new JdbcSosAdapter(jdbc);
        var now = Instant.now();
        // The SOS of a tracker waits for its alert.
        jdbc.sql("INSERT INTO sos_event (vehicle_id, source) VALUES (?, 'GT06')").param(f.vehicleA2).update();
        assertThat(registry.hasOpenSos(f.vehicleA2)).isTrue();
        assertThat(registry.hasOpenSos(f.vehicleA1)).isFalse();

        sos.openWaitingSos(1);
        assertThat(registry.hasOpenSos(f.vehicleA2)).isTrue();
        // An SOS that arrives during the archive is not lost.
        registry.archive(f.accountA, f.vehicleA2);
        var open = new JdbcAlertAdapter(jdbc, event -> { }).findVisible("admin-a", true);
        assertThat(open).hasSize(1);

        sos.attendAlert(f.accountA, open.getFirst().id(), f.adminA, "Called the driver", now);
        assertThat(registry.hasOpenSos(f.vehicleA2)).isFalse();
    }
}
