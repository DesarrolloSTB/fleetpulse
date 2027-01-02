package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteAhead;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** How long a route takes, and when the trip of now arrives (FTW-377). */
class TripArrivalPostgresTests extends TripPostgresFixture {
    private static final LineString ROAD = new LineString(List.of(List.of(1.0, 1.0), List.of(1.5, 1.5), List.of(2.0, 2.0)));

    @Test
    void theTripHasTheTimeOfItsRoute() {
        start(saved(CalculationType.TRUCK, 95.5));
        assertThat(trips.onTheWay()).singleElement().satisfies(ahead -> {
            assertThat(ahead.accountId()).isEqualTo(f.accountA);
            assertThat(ahead.vehicleId()).isEqualTo(f.vehicleA1);
            assertThat(ahead.startedAt().toInstant()).isEqualTo(now.toInstant());
            assertThat(ahead.road()).isEqualTo(ROAD);
            assertThat(ahead.plannedMinutes()).isEqualTo(95.5);
        });
    }

    @Test
    void aStraightLineAndAnOldRouteHaveNoTime() {
        start(saved(CalculationType.STRAIGHT_LINE, 95.5));
        assertThat(trips.onTheWay()).singleElement().extracting(RouteAhead::plannedMinutes).isNull();
        trips.change(trips.active().getFirst().id(), trip -> trip.cancelRoute(null, now));
        start(route);
        assertThat(trips.onTheWay()).singleElement().extracting(RouteAhead::plannedMinutes).isNull();
    }

    @Test
    void onlyTheTripOfNowHasAnArrival() {
        Trip trip = start(saved(CalculationType.TRUCK, 95.5));
        var leg = trip.routes().getFirst().id();
        trips.expectArrival(leg, now.plusHours(1));
        assertThat(arrival(trip).toInstant()).isEqualTo(now.plusHours(1).toInstant());
        trips.expectArrival(leg, null);
        assertThat(arrival(trip)).isNull();
        trips.expectArrival(leg, now.plusHours(1));
        trips.change(trip.id(), t -> t.arrive(null, now));
        assertThat(arrival(trip)).isNull();
    }

    @Test
    void anotherPathForgetsTheOldArrival() {
        Trip trip = start(saved(CalculationType.TRUCK, 95.5));
        var leg = trip.routes().getFirst().id();
        trips.expectArrival(leg, now.plusHours(1));
        SavedRoute right = saved(CalculationType.TRUCK, 30);
        trips.change(trip.id(), t -> t.correct(leg, right, true, null));
        assertThat(arrival(trip)).isNull();
        assertThat(trips.onTheWay()).singleElement().extracting(RouteAhead::plannedMinutes).isEqualTo(30.0);
    }

    @Test
    void theUpgradeCanRunAgain() throws Exception {
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-377.sql"));
        jdbc.sql("ALTER TABLE saved_route DROP COLUMN duration_min").update();
        jdbc.sql("ALTER TABLE trip_route DROP COLUMN planned_minutes, DROP COLUMN expected_arrival").update();
        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update();
        start(saved(CalculationType.TRUCK, 95.5));
        assertThat(trips.onTheWay()).hasSize(1);
    }

    private OffsetDateTime arrival(Trip trip) {
        return trips.get("admin-a", trip.id()).routes().getFirst().facts().expectedArrival();
    }

    private SavedRoute saved(CalculationType type, double minutes) {
        return new JdbcSavedRouteAdapter(jdbc).create(f.accountA, "New", new Place("A", 1, 1), new Place("B", 2, 2),
                new RouteCalculation(ROAD, 157, minutes, type), true);
    }

    private Trip start(SavedRoute saved) {
        return trips.change(plan(TripRoute.plan(saved, null, false)).id(), trip -> trip.start(now));
    }
}
