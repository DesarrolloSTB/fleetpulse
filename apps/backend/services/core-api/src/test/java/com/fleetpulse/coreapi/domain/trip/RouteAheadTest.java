package com.fleetpulse.coreapi.domain.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RouteAheadTest {
    /** One degree of the equator is 111.19 km: this road has 222.39 km. */
    private static final LineString ROAD = new LineString(List.of(List.of(-78.0, 0.0), List.of(-77.0, 0.0), List.of(-76.0, 0.0)));
    private static final Place START = new Place(null, 0, -78.0);
    private static final Place HALF = new Place(null, 0, -77.0);

    @Test
    void startsAtTheSpeedOfThePlan() {
        assertThat(route(ROAD, 240.0).minutesLeft(START, 0, 0).orElseThrow()).isCloseTo(240, within(0.1));
    }

    @Test
    void halfOfTheRoadAtTheSpeedOfThePlanIsHalfOfTheTime() {
        assertThat(route(ROAD, 240.0).minutesLeft(HALF, 111.19, 120).orElseThrow()).isCloseTo(120, within(0.1));
    }

    @Test
    void aSlowVehicleArrivesLater() {
        // It needed 180 minutes for the kilometers that the plan does in 120: now half of each one counts.
        assertThat(route(ROAD, 240.0).minutesLeft(HALF, 111.19, 180).orElseThrow()).isCloseTo(150, within(0.1));
    }

    @Test
    void theFirstStreetsOfACityDoNotChangeTheArrivalMuch() {
        // 5 km in 20 minutes is 15 km/h, and the plan is 55 km/h.
        var near = new Place(null, 0, -77.955);
        assertThat(route(ROAD, 240.0).minutesLeft(near, 5, 20).orElseThrow()).isBetween(235.0, 255.0);
    }

    @Test
    void anOldRouteWithoutPlanUsesTheRealSpeedAfterTwentyKilometers() {
        assertThat(route(ROAD, null).minutesLeft(HALF, 19, 25)).isEmpty();
        assertThat(route(ROAD, null).minutesLeft(HALF, 60, 60).orElseThrow()).isCloseTo(111.19, within(0.1));
    }

    @Test
    void nothingIsKnownFarFromTheRoadOrWithoutARoad() {
        var oneKilometerNorth = new Place(null, 0.009, -77.0);
        var straightLine = new LineString(List.of(List.of(-78.0, 0.0), List.of(-76.0, 0.0)));
        assertThat(route(ROAD, 240.0).minutesLeft(oneKilometerNorth, 111, 120)).isEmpty();
        assertThat(route(straightLine, 240.0).minutesLeft(HALF, 111, 120)).isEmpty();
    }

    @Test
    void atTheEndThereIsNothingLeft() {
        assertThat(route(ROAD, 240.0).minutesLeft(new Place(null, 0, -76.0), 222, 240)).hasValue(0.0);
    }

    private static RouteAhead route(LineString road, Double plannedMinutes) {
        return new RouteAhead(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(), road, plannedMinutes);
    }
}
