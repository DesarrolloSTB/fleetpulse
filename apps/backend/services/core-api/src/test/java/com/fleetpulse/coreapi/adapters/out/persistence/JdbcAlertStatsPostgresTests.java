package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JdbcAlertStatsPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void countsAlertsPerGuayaquilDayOnlyForRequestedVehicleAndAccount() {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);
        var adapter = new JdbcAlertAdapter(jdbc, mockPublisher());

        // 2026-12-20T04:59:00Z = 2026-12-19 23:59 Guayaquil
        insertAlert(jdbc, f.vehicleA1, Instant.parse("2026-12-20T04:59:00Z"));
        // 2026-12-20T05:01:00Z = 2026-12-20 00:01 Guayaquil
        insertAlert(jdbc, f.vehicleA1, Instant.parse("2026-12-20T05:01:00Z"));
        insertAlert(jdbc, f.vehicleA1, Instant.parse("2026-12-20T12:00:00Z"));
        // Other vehicle in same account and vehicle in another account must be excluded
        insertAlert(jdbc, f.vehicleA2, Instant.parse("2026-12-20T12:00:00Z"));
        insertAlert(jdbc, f.vehicleB1, Instant.parse("2026-12-20T12:00:00Z"));

        var counts = adapter.countByVehiclePerDay(
                f.accountA,
                f.vehicleA1,
                Instant.parse("2026-12-19T05:00:00Z"),
                Instant.parse("2026-12-21T05:00:00Z"),
                VehicleStatsCalculator.ZONE);

        assertThat(counts)
                .containsEntry(LocalDate.of(2026, 12, 19), 1)
                .containsEntry(LocalDate.of(2026, 12, 20), 2)
                .hasSize(2);

        // Wrong account for vehicleA1 must return empty
        assertThat(adapter.countByVehiclePerDay(
                f.accountB,
                f.vehicleA1,
                Instant.parse("2026-12-19T05:00:00Z"),
                Instant.parse("2026-12-21T05:00:00Z"),
                VehicleStatsCalculator.ZONE)).isEmpty();
    }

    @Test
    void listsEveryAlertThatStartedInTheRangeForEachUser() {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);
        var adapter = new JdbcAlertAdapter(jdbc, mockPublisher());
        var from = Instant.parse("2026-12-20T05:00:00Z");
        var to = Instant.parse("2026-12-21T05:00:00Z");
        insertAlert(jdbc, f.vehicleA1, from.minusSeconds(1));
        insertAlert(jdbc, f.vehicleA1, from);
        insertAlert(jdbc, f.vehicleA1, to);
        for (int i = 1; i <= 200; i++) insertAlert(jdbc, f.vehicleA2, from.plusSeconds(i));

        assertThat(adapter.findVisibleBetween("admin-a", false, from, to)).hasSize(201)
                .last().extracting(Alert::startedAt).isEqualTo(from);
        assertThat(adapter.findVisibleBetween("owner-a", false, from, to))
                .extracting(Alert::vehicleId).containsExactly(f.vehicleA1);
        assertThat(adapter.findVisibleBetween("admin-b", false, from, to)).isEmpty();
        assertThat(adapter.findVisibleBetween("admin-a", true, from, to)).isEmpty();
    }

    private static void insertAlert(JdbcClient jdbc, java.util.UUID vehicleId, Instant startedAt) {
        jdbc.sql("INSERT INTO alert (vehicle_id, type, started_at, closed_at) VALUES (?, 'OVER_SPEED', ?, ?)")
                .params(vehicleId, OffsetDateTime.ofInstant(startedAt, ZoneOffset.UTC),
                        OffsetDateTime.ofInstant(startedAt.plusSeconds(60), ZoneOffset.UTC))
                .update();
    }

    private static ApplicationEventPublisher mockPublisher() {
        return event -> {};
    }
}
