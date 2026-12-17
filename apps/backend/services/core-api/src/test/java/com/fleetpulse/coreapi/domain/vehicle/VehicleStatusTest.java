package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VehicleStatusTest {
    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @ParameterizedTest(name = "ignition {0}, data {1} s old -> {2}")
    @CsvSource({
            "true, 29, ONLINE",
            "true, 30, NO_SIGNAL",
            ", 29, ONLINE",         // a phone does not report the engine
            ", 30, NO_SIGNAL",
            "false, 0, PARKED",
            "false, 599, PARKED",
            "false, 600, NO_SIGNAL",
    })
    void followsTheTableOfTheSpec(Boolean ignition, long secondsOld, VehicleStatus expected) {
        assertThat(VehicleStatus.of(NOW.minusSeconds(secondsOld), ignition, NOW)).isEqualTo(expected);
    }
}
