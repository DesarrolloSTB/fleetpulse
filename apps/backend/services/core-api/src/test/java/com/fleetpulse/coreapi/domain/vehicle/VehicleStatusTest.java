package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VehicleStatusTest {
    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @ParameterizedTest(name = "ignition {0}, data {1} s old -> {2}")
    @CsvSource({
            "true, 36, ONLINE",         // the GPS of a truck on a straight road
            "true, 89, ONLINE",
            "true, 90, NO_SIGNAL",
            ", 89, ONLINE",             // a phone does not report the engine
            ", 90, NO_SIGNAL",
            "false, 0, PARKED",
            "false, 2399, PARKED",      // the GPS of a parked truck rests up to 31 minutes
            "false, 2400, NO_SIGNAL",
    })
    void followsTheTableOfTheSpec(Boolean ignition, long secondsOld, VehicleStatus expected) {
        Instant position = NOW.minusSeconds(secondsOld);
        assertThat(VehicleStatus.of(position, position, null, ignition, false, NOW)).isEqualTo(expected);
    }

    /** FTW-313: it is on a tow truck, and it sends a position every 5 minutes. */
    @Test
    void aVehicleThatMovesWithTheEngineOffIsNotParked() {
        Instant position = NOW.minusSeconds(299);
        assertThat(VehicleStatus.of(position, position, null, false, true, NOW)).isEqualTo(VehicleStatus.ONLINE);
        Instant old = NOW.minusSeconds(3600);
        assertThat(VehicleStatus.of(old, position, null, false, true, NOW)).as("no new positions")
                .isEqualTo(VehicleStatus.PARKED);
    }

    @ParameterizedTest
    @CsvSource({"-1, true, ONLINE", "-1, false, PARKED", "0, false, PARKED", "1, false, TRACKING_STOPPED"})
    void comparesStopToPositionEvenWhenEngineDataIsNewer(long offset, Boolean ignition, VehicleStatus expected) {
        Instant position = NOW.minusSeconds(5);
        assertThat(VehicleStatus.of(position, NOW, position.plusSeconds(offset), ignition, false, NOW))
                .isEqualTo(expected);
    }
}
