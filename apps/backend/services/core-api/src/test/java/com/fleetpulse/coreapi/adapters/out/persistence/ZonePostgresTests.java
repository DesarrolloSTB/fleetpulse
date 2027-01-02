package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.application.usecase.TripRejected.Reason;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.zone.TrackedVehicle;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice;
import com.fleetpulse.coreapi.domain.zone.ZoneStay;
import com.fleetpulse.coreapi.domain.zone.ZoneVisit;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ZonePostgresTests extends TripPostgresFixture {
    @Test
    void createsReadsAndScopesNamesByAccount() {
        var adapter = new JdbcZoneAdapter(jdbc);
        var quiet = adapter.create(zone(f.accountA, "Quiet", 100, null, now.toInstant()));
        var notice = new ZoneNotice(ZoneNotice.When.BOTH,
                new ZoneNotice.Hours(LocalTime.of(8, 0), LocalTime.of(18, 0)));
        var notified = adapter.create(zone(f.accountA, "Yard", 200, notice, now.toInstant()));
        assertThat(adapter.findByAccount(f.accountA)).containsExactly(quiet, notified);
        assertThat(adapter.findByAccount(f.accountB)).isEmpty();
        assertThatThrownBy(() -> adapter.create(zone(f.accountA, "Quiet", 100, null, now.toInstant())))
                .isInstanceOfSatisfying(TripRejected.class, error -> assertThat(error.reason()).isEqualTo(Reason.ZONE_NAME_TAKEN));
        assertThat(adapter.create(zone(f.accountB, "Quiet", 100, null, now.toInstant())).accountId()).isEqualTo(f.accountB);
    }

    @Test
    void renamingPreservesPlacementAndOpenVisits() {
        var adapter = new JdbcZoneAdapter(jdbc);
        var visits = new JdbcZoneVisitAdapter(jdbc);
        Zone saved = adapter.create(zone(f.accountA, "Old", 100, null, now.toInstant()));
        var open = new ZoneVisit(saved.id(), f.vehicleA1, now.minusHours(1).toInstant(), true);
        visits.open(open);
        Zone renamed = new Zone(saved.id(), f.accountA, "New", saved.lat(), saved.lon(), saved.radius(),
                saved.notice(), now.plusHours(1).toInstant());
        assertThat(adapter.update(renamed)).hasValueSatisfying(row -> assertThat(row.placedAt()).isEqualTo(saved.placedAt()));
        assertThat(visits.findOpen()).containsExactly(open);
    }

    @Test
    void movingCircleUpdatesPlacementAndRemovesOnlyOpenVisits() {
        var adapter = new JdbcZoneAdapter(jdbc);
        var visits = new JdbcZoneVisitAdapter(jdbc);
        Zone saved = adapter.create(zone(f.accountA, "Depot", 100, null, now.toInstant()));
        visits.open(new ZoneVisit(saved.id(), f.vehicleA1, now.minusHours(2).toInstant(), false));
        jdbc.sql("INSERT INTO zone_visit (zone_id, vehicle_id, entered_at, confirmed, left_at) VALUES (?, ?, ?, TRUE, ?)")
                .params(saved.id(), f.vehicleA1, now.minusHours(3), now.minusHours(1)).update();
        var moved = new Zone(saved.id(), f.accountA, saved.name(), saved.lat(), saved.lon(), 200, null,
                now.plusHours(1).toInstant());
        assertThat(adapter.update(moved)).hasValueSatisfying(row -> assertThat(row.placedAt()).isEqualTo(moved.placedAt()));
        assertThat(visits.findOpen()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM zone_visit WHERE zone_id = ? AND left_at IS NOT NULL")
                .param(saved.id()).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void anotherAccountCannotUpdateOrDeleteTheZone() {
        var adapter = new JdbcZoneAdapter(jdbc);
        Zone saved = adapter.create(zone(f.accountA, "Depot", 100, null, now.toInstant()));
        assertThat(adapter.update(new Zone(saved.id(), f.accountB, "Taken", 1, 1, 200, null,
                now.plusHours(1).toInstant()))).isEmpty();
        assertThat(adapter.delete(f.accountB, saved.id())).isFalse();
        assertThat(adapter.findByAccount(f.accountA)).containsExactly(saved);
        assertThat(adapter.findByAccount(f.accountB)).isEmpty();
    }

    @Test
    void aVisitOpensConfirmsAndClosesOnlyOnce() {
        var savedZone = new JdbcZoneAdapter(jdbc).create(zone(f.accountA, "Depot", 100, null, now.toInstant()));
        var visits = new JdbcZoneVisitAdapter(jdbc);
        var unconfirmed = new ZoneVisit(savedZone.id(), f.vehicleA1, now.minusHours(1).toInstant(), false);
        var confirmed = new ZoneVisit(savedZone.id(), f.vehicleA2, now.minusHours(1).toInstant(), true);
        visits.open(unconfirmed);
        visits.open(new ZoneVisit(savedZone.id(), f.vehicleA1, now.toInstant(), true));
        visits.open(confirmed);
        assertThat(visits.findOpen()).containsExactlyInAnyOrder(unconfirmed, confirmed);
        assertThat(visits.confirm(unconfirmed)).isTrue();
        assertThat(visits.confirm(unconfirmed)).isFalse();
        assertThat(visits.close(confirmed, now.toInstant())).isTrue();
        assertThat(visits.close(confirmed, now.toInstant())).isFalse();
    }

    @Test
    void forgetsOnlyAVisitThatIsNotConfirmed() {
        var depot = new JdbcZoneAdapter(jdbc).create(zone(f.accountA, "Depot", 100, null, now.toInstant()));
        var visits = new JdbcZoneVisitAdapter(jdbc);
        var touched = new ZoneVisit(depot.id(), f.vehicleA1, now.toInstant(), false);
        var inside = new ZoneVisit(depot.id(), f.vehicleA2, now.toInstant(), true);
        for (var visit : List.of(touched, inside)) {
            visits.open(visit);
            visits.forget(visit);
        }
        assertThat(visits.findOpen()).containsExactly(inside);
    }

    @Test
    void trackingUsesOnlyActiveVehiclesOfAccountsWithZones() {
        new JdbcZoneAdapter(jdbc).create(zone(f.accountA, "Depot", 100, null, now.toInstant()));
        jdbc.sql("UPDATE vehicle SET state = 'ARCHIVED', archived_at = NOW() WHERE id = ?").param(f.vehicleA2).update();
        assertThat(new JdbcZoneVisitAdapter(jdbc).findVehicles()).containsExactlyInAnyOrder(
                new TrackedVehicle(f.vehicleA1, f.accountA),
                new TrackedVehicle(f.vehicleA3, f.accountA));
    }

    @Test
    void vehicleShowsSmallestConfirmedZoneAndHidesUnconfirmedOrClosedVisits() {
        var zones = new JdbcZoneAdapter(jdbc);
        Zone small = zones.create(zone(f.accountA, "Small", 100, null, now.toInstant()));
        Zone big = zones.create(zone(f.accountA, "Big", 300, null, now.toInstant()));
        Instant entered = now.minusHours(1).toInstant();
        var visits = new JdbcZoneVisitAdapter(jdbc);
        visits.open(new ZoneVisit(big.id(), f.vehicleA1, entered.minusSeconds(1), true));
        visits.open(new ZoneVisit(small.id(), f.vehicleA1, entered, true));
        var catalog = new JdbcVehicleCatalogAdapter(jdbc);
        assertThat(catalog.findVisibleTo("admin-a").getFirst().zone()).isEqualTo(new ZoneStay("Small", entered));
        jdbc.sql("UPDATE zone_visit SET confirmed = FALSE").update();
        assertThat(catalog.findVisibleTo("admin-a").getFirst().zone()).isNull();
        jdbc.sql("UPDATE zone_visit SET confirmed = TRUE WHERE zone_id = ?").param(big.id()).update();
        assertThat(catalog.findVisibleTo("admin-a").getFirst().zone())
                .isEqualTo(new ZoneStay("Big", entered.minusSeconds(1)));
        jdbc.sql("UPDATE zone_visit SET left_at = ? WHERE zone_id = ?").params(now, big.id()).update();
        assertThat(catalog.findVisibleTo("admin-a").getFirst().zone()).isNull();
    }

    @Test
    void notedAlertIsAlreadyClosedAtItsStart() {
        Instant at = now.toInstant();
        var live = new LiveState(1, 2, null, null, null, at, true, VehicleStatus.ONLINE, null, at, null, null, null, null, null);
        var alerts = new JdbcAlertAdapter(jdbc, mock(ApplicationEventPublisher.class));
        alerts.note(f.accountA, f.vehicleA1, AlertType.ZONE_ENTERED, "Depot", at, live);
        assertThat(alerts.findVisible("admin-a", false)).singleElement().satisfies(alert -> {
            assertThat(alert.value()).isEqualTo("Depot");
            assertThat(alert.startedAt()).isEqualTo(at);
            assertThat(alert.closedAt()).isEqualTo(at);
        });
    }

    private static Zone zone(UUID account, String name, int radius, ZoneNotice notice, Instant placedAt) {
        return new Zone(UUID.randomUUID(), account, name, 0, 0, radius, notice, placedAt);
    }
}
