package com.fleetpulse.coreapi.domain.zone;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ZoneTest {
    private static final Instant PLACED = Instant.parse("2027-01-02T00:00:00Z");
    private static final Instant FIRST = PLACED.plusSeconds(1);
    private static final UUID ZONE_ID = UUID.randomUUID();
    private static final UUID VEHICLE_ID = UUID.randomUUID();
    private final Zone zone = new Zone(ZONE_ID, UUID.randomUUID(), "Home", 0, 0, 1_000, null, PLACED);

    @Test
    void positionsStartAndConfirmAVisit() {
        assertThat(zone.next(null, 0.02, 0, FIRST)).isEqualTo(Zone.Step.NOTHING);
        assertThat(zone.next(null, 0, 0, PLACED)).isEqualTo(Zone.Step.ALREADY_INSIDE);
        assertThat(zone.next(null, 0, 0, FIRST)).isEqualTo(Zone.Step.FIRST_INSIDE);
        var visit = new ZoneVisit(ZONE_ID, VEHICLE_ID, FIRST, false);
        assertThat(zone.next(visit, 0, 0, FIRST)).isEqualTo(Zone.Step.NOTHING);
        assertThat(zone.next(visit, 0, 0, FIRST.plusSeconds(1))).isEqualTo(Zone.Step.ENTERED);
        assertThat(zone.next(visit, 0.01, 0, FIRST.plusSeconds(2))).isEqualTo(Zone.Step.ONLY_TOUCHED);
    }

    @Test
    void confirmedVisitLeavesOnlyBeyondTheMargin() {
        var visit = new ZoneVisit(ZONE_ID, VEHICLE_ID, FIRST, true);
        // 1,045 m and 1,056 m from the center.
        assertThat(zone.next(visit, 0.0094, 0, FIRST.plusSeconds(1))).isEqualTo(Zone.Step.NOTHING);
        assertThat(zone.next(visit, 0.0095, 0, FIRST.plusSeconds(1))).isEqualTo(Zone.Step.LEFT);
    }

    @Test
    void noticesMatchSideAndLocalHours() {
        var enter = new ZoneNotice(ZoneNotice.When.ENTER, null);
        var leave = new ZoneNotice(ZoneNotice.When.LEAVE, null);
        var both = new ZoneNotice(ZoneNotice.When.BOTH, null);
        assertThat(enter.wants(true, PLACED)).isTrue();
        assertThat(enter.wants(false, PLACED)).isFalse();
        assertThat(leave.wants(false, PLACED)).isTrue();
        assertThat(both.wants(true, PLACED)).isTrue();
        assertThat(both.wants(false, PLACED)).isTrue();

        var day = new ZoneNotice(ZoneNotice.When.BOTH,
                new ZoneNotice.Hours(LocalTime.of(8, 0), LocalTime.of(18, 0)));
        assertThat(day.wants(true, Instant.parse("2027-01-02T13:00:00Z"))).isTrue();
        assertThat(day.wants(false, Instant.parse("2027-01-02T23:00:00Z"))).isFalse();
        var night = new ZoneNotice(ZoneNotice.When.BOTH,
                new ZoneNotice.Hours(LocalTime.of(22, 0), LocalTime.of(5, 0)));
        assertThat(night.wants(true, Instant.parse("2027-01-03T03:30:00Z"))).isTrue();
        assertThat(night.wants(false, Instant.parse("2027-01-02T12:00:00Z"))).isFalse();
    }
}
