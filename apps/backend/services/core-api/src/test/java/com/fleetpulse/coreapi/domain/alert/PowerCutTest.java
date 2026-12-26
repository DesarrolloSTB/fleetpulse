package com.fleetpulse.coreapi.domain.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PowerCutTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    @ParameterizedTest(name = "powered {0}, {1}, open {2} -> {3}")
    @CsvSource({
        "false, PARKED, false, OPEN",
        "false, ONLINE, true, KEEP",
        "true, ONLINE, true, CLOSE",
        "true, ONLINE, false, KEEP",
        " , ONLINE, true, KEEP",
        " , ONLINE, false, KEEP",
        "false, NO_SIGNAL, false, KEEP",
        "true, TRACKING_STOPPED, true, KEEP"})
    void opensWhenTheGpsLosesThePowerOfTheVehicle(Boolean powered, VehicleStatus status, boolean open,
                                                  Action expected) {
        var vehicle = new MonitoredVehicle(UUID.randomUUID(), UUID.randomUUID(), false, false, 90,
                open ? Set.of(AlertType.POWER_CUT) : Set.of(), null);
        var live = new LiveState(0, 0, 0.0, null, null, NOW, true, status, null, NOW, 100, powered, null, null, null);
        var changes = new AlertPolicy().evaluate(vehicle, live, NOW).changes();
        assertThat(changes.get(AlertType.POWER_CUT).action()).isEqualTo(expected);
        assertThat(changes.get(AlertType.LOW_BATTERY).action()).isEqualTo(Action.KEEP);
    }
}
