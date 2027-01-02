package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class ShareLinkRevocationPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void vehicleFormReassignmentAndNewDriverSaveRevokeDisplacedDriverLinks() {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);
        var shareLinks = new JdbcShareLinkAdapter(jdbc);
        var userDirectory = new JdbcUserDirectoryAdapter(jdbc, shareLinks);
        var vehicleRegistry = new JdbcVehicleRegistryAdapter(jdbc, shareLinks);
        Instant future = Instant.now().plus(2, ChronoUnit.HOURS);

        shareLinks.save(f.vehicleA1, "drv-tok-1", future, f.driverA, null);
        shareLinks.save(f.vehicleA1, "own-tok-1", future, f.ownerA, null);
        shareLinks.save(f.vehicleA1, "adm-tok-1", future, f.adminA, null);

        vehicleRegistry.update(f.accountA, f.vehicleA1, new NewVehicle(
                "A-001", VehicleType.TRUCK, "Hino", null, List.of(), null, "PHONE"));

        assertThat(shareLinks.findByToken("drv-tok-1").orElseThrow().revoked()).isTrue();
        assertThat(shareLinks.findByToken("own-tok-1").orElseThrow().revoked()).isTrue();
        assertThat(shareLinks.findByToken("adm-tok-1").orElseThrow().revoked()).isFalse();

        // Clear vehicleA3's driver so driverA can be assigned back to vehicleA1 (one vehicle per driver).
        jdbc.sql("UPDATE vehicle SET driver_id = NULL WHERE id = ?").param(f.vehicleA3).update();
        vehicleRegistry.update(f.accountA, f.vehicleA1, new NewVehicle(
                "A-001", VehicleType.TRUCK, "Hino", f.driverA, List.of(f.ownerA), null, "PHONE"));
        shareLinks.save(f.vehicleA1, "drv-tok-2", future, f.driverA, null);

        userDirectory.save(f.accountA, "new-driver-sub", new NewUser(
                "New Driver", "new-driver@test.io", ManagedRole.DRIVER, "+593990009999",
                false, true, List.of(f.vehicleA1)));

        assertThat(shareLinks.findByToken("drv-tok-2").orElseThrow().revoked()).isTrue();
        assertThat(shareLinks.findByToken("adm-tok-1").orElseThrow().revoked()).isFalse();
    }

    /** The driver creates a link while an uncommitted change already took the vehicle away. */
    @Test
    void linkCreatedDuringAReassignmentIsRejected() throws Exception {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = JdbcClient.create(dataSource);
        // Another data source, so it reads outside the open transaction.
        var observer = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        var f = VehicleFixtures.seed(jdbc);
        var shareLinks = new JdbcShareLinkAdapter(jdbc);
        var registry = new JdbcVehicleRegistryAdapter(jdbc, shareLinks);
        Instant future = Instant.now().plus(2, ChronoUnit.HOURS);

        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<?> creation = tx.execute(status -> {
                registry.update(f.accountA, f.vehicleA1, new NewVehicle(
                        "A-001", VehicleType.TRUCK, "Hino", null, List.of(f.ownerA), null, "PHONE"));
                Future<?> waiting = executor.submit(() -> tx.execute(
                        inner -> shareLinks.save(f.vehicleA1, "race-tok", future, f.driverA, null)));
                await().atMost(Duration.ofSeconds(10)).until(() -> observer.sql(
                        "SELECT COUNT(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'")
                        .query(Integer.class).single() > 0);
                return waiting;
            });
            assertThatThrownBy(() -> creation.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ShareLinkRejected.class);
        }
        assertThat(shareLinks.findByToken("race-tok")).isEmpty();
    }
}
