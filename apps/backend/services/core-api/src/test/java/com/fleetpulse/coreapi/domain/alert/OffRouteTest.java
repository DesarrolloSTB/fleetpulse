package com.fleetpulse.coreapi.domain.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Change;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** One degree of latitude is 111,195 m: 0.0045 is 500.4 m and 0.0044 is 489.3 m. */
class OffRouteTest {
    private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");
    /** East along the equator, and then north. */
    private static final LineString ROAD =
            new LineString(List.of(List.of(-78.50, 0.0), List.of(-78.40, 0.0), List.of(-78.40, 0.10)));

    @ParameterizedTest
    @CsvSource({
        "0.0044, -78.45, false, KEEP",
        "0.0046, -78.45, false, OPEN",
        "0.0046, -78.45, true, KEEP",
        "0.0044, -78.45, true, CLOSE",
        "0.0500, -78.3956, false, KEEP",
        "0.0500, -78.39, false, OPEN",
        "-0.10, -78.60, false, OPEN"})
    void opensOverFiveHundredMetresAndClosesBackOnTheRoute(double lat, double lon, boolean open, Action expected) {
        assertThat(change(ROAD, live(lat, lon, VehicleStatus.ONLINE), open).action()).isEqualTo(expected);
    }

    @Test
    void saysHowFarTheVehicleIs() {
        Change change = change(ROAD, live(0.01, -78.45, VehicleStatus.ONLINE), false);
        assertThat(change.value()).isEqualTo("1112 m from the route");
        assertThat(change.startedAt()).isEqualTo(NOW);
    }

    @Test
    void theEndOfTheTripClosesTheAlertAndNoTripOpensNone() {
        LiveState far = live(1, -78, VehicleStatus.ONLINE);
        assertThat(change(null, far, true).action()).isEqualTo(Action.CLOSE);
        assertThat(change(null, far, false).action()).isEqualTo(Action.KEEP);
    }

    @Test
    void anOldPositionDecidesNothing() {
        assertThat(change(ROAD, null, true).action()).isEqualTo(Action.KEEP);
        assertThat(change(ROAD, live(1, -78, VehicleStatus.NO_SIGNAL), false).action()).isEqualTo(Action.KEEP);
        assertThat(change(ROAD, live(0, -78.45, VehicleStatus.NO_SIGNAL), true).action()).isEqualTo(Action.KEEP);
    }

    @Test
    void aSavedWayOfTheRouteIsNotOffRoute() {
        var coast = new LineString(List.of(List.of(-78.50, 0.5), List.of(-78.45, 0.5), List.of(-78.40, 0.5)));
        var onTheCoast = live(0.5, -78.45, VehicleStatus.ONLINE);
        assertThat(change(ROAD, onTheCoast, false).action()).isEqualTo(Action.OPEN);
        var road = new PlannedRoad(UUID.randomUUID(), List.of(ROAD, coast), true);
        assertThat(decide(road, onTheCoast, true).changes().get(AlertType.OFF_ROUTE).action()).isEqualTo(Action.CLOSE);
    }

    /** The truck is in Quito and somebody starts its next route, which begins in another city (FTW-251). */
    @ParameterizedTest
    @CsvSource({
        "0.3000, ONLINE, false, KEEP, false",
        "0.0000, NO_SIGNAL, false, KEEP, false",
        "0.0044, ONLINE, false, KEEP, true",
        "0.0046, ONLINE, true, OPEN, true"})
    void opensOnlyAfterTheVehicleWasOnTheRoad(double lat, VehicleStatus status, boolean reached, Action expected,
                                              boolean nowReached) {
        var decision = decide(new PlannedRoad(UUID.randomUUID(), List.of(ROAD), reached), live(lat, -78.45, status), false);
        assertThat(decision.changes().get(AlertType.OFF_ROUTE).action()).isEqualTo(expected);
        assertThat(decision.reachedRoad()).isEqualTo(nowReached);
    }

    private static Change change(@Nullable LineString line, @Nullable LiveState live, boolean open) {
        var road = line == null ? null : new PlannedRoad(UUID.randomUUID(), List.of(line), true);
        return decide(road, live, open).changes().get(AlertType.OFF_ROUTE);
    }

    private static AlertPolicy.Decision decide(@Nullable PlannedRoad road, @Nullable LiveState live, boolean open) {
        var vehicle = new MonitoredVehicle(UUID.randomUUID(), UUID.randomUUID(), false, false, 90,
                open ? Set.of(AlertType.OFF_ROUTE) : Set.of(), road);
        return new AlertPolicy().evaluate(vehicle, live, NOW);
    }

    private static LiveState live(double lat, double lon, VehicleStatus status) {
        return new LiveState(lat, lon, 40.0, null, true, NOW, status == VehicleStatus.ONLINE, status, null, NOW,
                null, null, null, null, null);
    }
}
