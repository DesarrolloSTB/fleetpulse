package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VehicleStatusTest {
    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @ParameterizedTest(name = "ignition {0}, {1} km/h, data {2} s old -> {3}")
    @CsvSource({
            "true, 40, 29, ONLINE",
            "true, 40, 30, NO_SIGNAL",
            ", 40, 29, ONLINE",         // a phone does not report the engine
            ", 40, 30, NO_SIGNAL",
            ", 5.5, 30, NO_SIGNAL",
            ", 5.4, 89, ONLINE",        // a still phone sends one position per minute
            ", 5.4, 90, NO_SIGNAL",
            ", , 89, ONLINE",           // a position without speed comes from the network, not from the road
            ", , 90, NO_SIGNAL",
            "false, 0, 0, PARKED",
            "false, 0, 2399, PARKED",    // the GPS of a parked truck rests up to 31 minutes
            "false, 0, 2400, NO_SIGNAL",
    })
    void followsTheTableOfTheSpec(Boolean ignition, Double kmh, long secondsOld, VehicleStatus expected) {
        Instant position = NOW.minusSeconds(secondsOld);
        assertThat(VehicleStatus.of(position, position, null, ignition, kmh, false, NOW)).isEqualTo(expected);
    }

    /** FTW-313: it is on a tow truck, and it sends a position every 5 minutes. */
    @Test
    void aVehicleThatMovesWithTheEngineOffIsNotParked() {
        Instant position = NOW.minusSeconds(299);
        assertThat(VehicleStatus.of(position, position, null, false, 0.0, true, NOW)).isEqualTo(VehicleStatus.ONLINE);
        Instant old = NOW.minusSeconds(3600);
        assertThat(VehicleStatus.of(old, position, null, false, 0.0, true, NOW)).as("no new positions")
                .isEqualTo(VehicleStatus.PARKED);
    }

    @ParameterizedTest
    @CsvSource({"-1, true, ONLINE", "-1, false, PARKED", "0, false, PARKED", "1, false, TRACKING_STOPPED"})
    void comparesStopToPositionEvenWhenEngineDataIsNewer(long offset, Boolean ignition, VehicleStatus expected) {
        Instant position = NOW.minusSeconds(5);
        assertThat(VehicleStatus.of(position, NOW, position.plusSeconds(offset), ignition, 40.0, false, NOW))
                .isEqualTo(expected);
    }
}
