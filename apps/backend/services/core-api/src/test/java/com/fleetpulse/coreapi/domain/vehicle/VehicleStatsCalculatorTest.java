package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class VehicleStatsCalculatorTest {

    @Test
    void haversineMatchesKnownDistanceWithinTolerance() {
        // 1 degree of latitude along the equator/meridian is ~111.195 km.
        double km = VehicleStatsCalculator.haversineKm(0.0, -78.0, 1.0, -78.0);
        assertThat(km).isCloseTo(111.195, within(0.2));
    }

    @Test
    void singlePointProducesZeroKmAndZeroMovingMinutes() {
        var calc = new VehicleStatsCalculator();
        calc.accept(point(-0.2, -78.5, "2026-12-20T15:00:00Z", "45"));

        var stats = calc.result();
        assertThat(stats).hasSize(1);
        assertThat(stats.getFirst().date()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(stats.getFirst().distanceKm()).isZero();
        assertThat(stats.getFirst().movingMinutes()).isZero();
        assertThat(stats.getFirst().maxSpeedKmh()).isEqualTo(45.0);
    }

    @Test
    void nullSpeedExactlyFiveAndLongGapDoNotCountAsMoving() {
        var calc = new VehicleStatsCalculator();
        // p1 -> p2: null speed, 2 min gap => not moving
        calc.accept(point(-0.20, -78.50, "2026-12-20T15:00:00Z", null));
        // p2 -> p3: speed = 5.0 (exactly 5 is NOT moving), 2 min gap => not moving
        calc.accept(point(-0.21, -78.50, "2026-12-20T15:02:00Z", "5.0"));
        // p3 -> p4: speed = 5.1 (> 5), 5 min gap (<= 5 min) => moving 5.0 min
        calc.accept(point(-0.22, -78.50, "2026-12-20T15:04:00Z", "5.1"));
        // p4 -> p5: speed = 60, 6 min gap (> 5 min) => not moving, but updates maxSpeedKmh and distance
        calc.accept(point(-0.23, -78.50, "2026-12-20T15:09:00Z", "60"));
        calc.accept(point(-0.24, -78.50, "2026-12-20T15:15:00Z", "10"));

        var day = calc.result().getFirst();
        assertThat(day.movingMinutes()).isCloseTo(5.0, within(0.001));
        assertThat(day.firstStartAt()).isEqualTo("2026-12-20T15:04:00Z");
        assertThat(day.lastStopAt()).isEqualTo("2026-12-20T15:09:00Z");
        assertThat(day.maxSpeedKmh()).isEqualTo(60.0);
        assertThat(day.distanceKm()).isCloseTo(
                VehicleStatsCalculator.haversineKm(-0.20, -78.50, -0.24, -78.50), within(0.01));
    }

    @Test
    void aStillGpsAddsNoDistance() {
        var calc = new VehicleStatsCalculator();
        for (int i = 0; i < 60; i++) {
            // About 11 m to the north and back.
            calc.accept(point(i % 2 == 0 ? -0.2000 : -0.1999, -78.50, "2026-12-20T15:%02d:00Z".formatted(i), "0"));
        }

        assertThat(calc.result().getFirst().distanceKm()).isZero();
        assertThat(calc.result().getFirst().hasPositions()).isTrue();
        assertThat(calc.result().getFirst().firstStartAt()).isNull();
    }

    @Test
    void theSmallStepsOfASlowVehicleAddUp() {
        var calc = new VehicleStatsCalculator();
        for (int i = 0; i <= 50; i++) {
            calc.accept(point(-0.2 + i * 0.0001, -78.50, "2026-12-20T15:%02d:00Z".formatted(i), "4"));
        }

        assertThat(calc.result().getFirst().distanceKm()).isCloseTo(
                VehicleStatsCalculator.haversineKm(-0.2, -78.50, -0.195, -78.50), within(0.001));
    }

    @Test
    void splitsDaysAtGuayaquilMidnightNotUtcAndDoesNotJoinAcrossDays() {
        var calc = new VehicleStatsCalculator();
        // 2026-12-20T04:59:00Z = 2026-12-19 23:59 Guayaquil (UTC-5)
        calc.accept(point(-0.20, -78.50, "2026-12-20T04:59:00Z", "80"));
        // 2026-12-20T05:01:00Z = 2026-12-20 00:01 Guayaquil (UTC-5)
        calc.accept(point(-1.20, -78.50, "2026-12-20T05:01:00Z", "30"));

        var stats = calc.result();
        assertThat(stats).hasSize(2);
        assertThat(stats.get(0).date()).isEqualTo(LocalDate.of(2026, 12, 19));
        assertThat(stats.get(0).distanceKm()).isZero();
        assertThat(stats.get(0).movingMinutes()).isZero();
        assertThat(stats.get(0).maxSpeedKmh()).isEqualTo(80.0);

        assertThat(stats.get(1).date()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(stats.get(1).distanceKm()).isZero();
        assertThat(stats.get(1).movingMinutes()).isZero();
        assertThat(stats.get(1).maxSpeedKmh()).isEqualTo(30.0);
    }

    @Test
    void includesAlertOnlyDaysAndOmitsEmptyDays() {
        var calc = new VehicleStatsCalculator();
        calc.addAlerts(LocalDate.of(2026, 12, 18), 2);
        calc.addAlerts(LocalDate.of(2026, 12, 19), 0);

        var stats = calc.result();
        assertThat(stats).containsExactly(new VehicleDailyStats(
                LocalDate.of(2026, 12, 18), 0.0, 0.0, null, 0.0, 2, false, null, null));
    }

    @Test
    void theEngineOnWithoutMovingIsIdle() {
        var calc = new VehicleStatsCalculator();
        calc.accept(point("12:00", "40", true));
        calc.accept(point("12:04", "0", true));
        calc.accept(point("12:08", "3", true));
        calc.accept(point("12:10", "30", true));
        calc.accept(point("12:12", "0", false));
        calc.accept(point("12:15", "0", true));
        // The GPS was silent: nobody knows what the engine did.
        calc.accept(point("12:45", "0", true));

        var day = calc.result().getFirst();
        assertThat(day.idleMinutes()).isCloseTo(6, within(0.001));
        assertThat(day.movingMinutes()).isCloseTo(6, within(0.001));
    }

    @Test
    void aLatePositionSaysNothingAboutTheEngine() {
        var calc = new VehicleStatsCalculator();
        calc.accept(point("12:00", "0", true));
        calc.accept(point("12:02", "0", null));
        calc.accept(point("12:04", "0", true));
        calc.accept(point("12:05", "0", false));
        assertThat(calc.result().getFirst().idleMinutes()).isCloseTo(3, within(0.001));
    }

    @Test
    void withAPhoneTheEngineIsNotKnownAndItIsNotZero() {
        var calc = new VehicleStatsCalculator();
        calc.accept(point("12:00", "0", null));
        calc.accept(point("12:02", "0", null));
        assertThat(calc.result().getFirst().idleMinutes()).isNull();
    }

    private static HistoryPoint point(String time, String speed, Boolean ignition) {
        return new HistoryPoint(BigDecimal.ZERO, BigDecimal.ZERO, Instant.parse("2026-12-20T" + time + ":00Z"),
                new BigDecimal(speed), null, ignition);
    }

    private static HistoryPoint point(double lat, double lon, String time, String speed) {
        return new HistoryPoint(
                BigDecimal.valueOf(lat),
                BigDecimal.valueOf(lon),
                Instant.parse(time),
                speed == null ? null : new BigDecimal(speed),
                null,
                null);
    }
}
