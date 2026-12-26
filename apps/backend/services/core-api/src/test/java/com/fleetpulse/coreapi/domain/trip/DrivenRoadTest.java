package com.fleetpulse.coreapi.domain.trip;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** One hundredth of a degree is 1.1 km. The known road goes 33 km to the east along the equator. */
class DrivenRoadTest {

    private static final LineString KNOWN =
            new LineString(List.of(List.of(0.0, 0.0), List.of(0.15, 0.0), List.of(0.3, 0.0)));
    private final DrivenRoad road = new DrivenRoad(List.of(KNOWN));

    @Test
    void theKnownRoadIsNotAnotherWay() {
        drive(0, 0.3, 0.004);
        assertThat(road.isOtherWay()).isFalse();
    }

    @Test
    void aLongPartFarFromTheRoadIsAnotherWay() {
        drive(0, 0.05, 0);
        drive(0.05, 0.15, 0.05);
        drive(0.15, 0.3, 0);
        assertThat(road.isOtherWay()).isTrue();
        assertThat(road.line(false).coordinates()).first().isEqualTo(List.of(0.0, 0.0));
        assertThat(road.line(true).coordinates()).last().isEqualTo(List.of(0.0, 0.0));
    }

    @Test
    void aStopNearTheRoadIsNot() {
        drive(0, 0.1, 0);
        drive(0.1, 0.13, 0.01);
        drive(0.13, 0.3, 0);
        assertThat(road.isOtherWay()).isFalse();
    }

    @Test
    void oneWrongPositionIsNot() {
        drive(0, 0.1, 0);
        road.accept(5, 5);
        drive(0.1, 0.3, 0);
        assertThat(road.isOtherWay()).isFalse();
    }

    @Test
    void theDriveToTheFirstPlaceDoesNotCount() {
        drive(-0.2, -0.05, 0.1);
        drive(0, 0.3, 0);
        assertThat(road.isOtherWay()).isFalse();
        assertThat(road.line(false).coordinates()).first().isEqualTo(List.of(0.0, 0.0));
    }

    @Test
    void aWayThatIsAlreadyKnownIsNot() {
        var other = new LineString(List.of(List.of(0.0, 0.05), List.of(0.15, 0.05), List.of(0.3, 0.05)));
        var known = new DrivenRoad(List.of(KNOWN, other));
        for (int i = 0; i <= 30; i++) known.accept(0.05, i / 100.0);
        assertThat(known.isOtherWay()).isFalse();
    }

    @Test
    void aStraightLineIsNotARoadToCompareWith() {
        var straight = new DrivenRoad(List.of(new LineString(List.of(List.of(0.0, 0.0), List.of(0.3, 0.0)))));
        for (int i = 0; i <= 30; i++) straight.accept(0.05, i / 100.0);
        assertThat(straight.isOtherWay()).isFalse();
    }

    /** One position each 0.55 km. */
    private void drive(double from, double to, double lat) {
        for (double lon = from; lon <= to; lon += 0.005) road.accept(lat, lon);
    }
}
