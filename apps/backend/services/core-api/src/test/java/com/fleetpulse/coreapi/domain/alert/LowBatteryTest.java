package com.fleetpulse.coreapi.domain.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Change;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LowBatteryTest {
    private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");

    @ParameterizedTest(name = "battery {0}, powered {1}, {2}, open {3} -> {4}")
    @CsvSource({
        "16, , ONLINE, false, KEEP",
        "15, , ONLINE, false, OPEN",
        "15, , ONLINE, true, KEEP",
        "24, , ONLINE, true, KEEP",
        "25, , ONLINE, true, CLOSE",
        "100, false, PARKED, false, OPEN",
        "100, false, PARKED, true, KEEP",
        "100, true, PARKED, true, CLOSE",
        " , true, ONLINE, true, CLOSE",
        " , , ONLINE, false, KEEP",
        "5, false, NO_SIGNAL, false, KEEP",
        "100, true, NO_SIGNAL, true, KEEP",
        "5, , TRACKING_STOPPED, false, KEEP"})
    void opensWithLittleBatteryOrWithoutPower(Integer battery, Boolean powered, VehicleStatus status, boolean open,
                                              Action expected) {
        assertThat(change(battery, powered, status, open).action()).isEqualTo(expected);
    }

    @Test
    void saysWhatHappened() {
        assertThat(change(12, null, VehicleStatus.ONLINE, false).value()).isEqualTo("Battery at 12%");
        assertThat(change(5, false, VehicleStatus.ONLINE, false).value())
                .isEqualTo("GPS without power from the vehicle");
    }

    private static Change change(Integer battery, Boolean powered, VehicleStatus status, boolean open) {
        var vehicle = new MonitoredVehicle(UUID.randomUUID(), UUID.randomUUID(), false, false, 90,
                open ? Set.of(AlertType.LOW_BATTERY) : Set.of(), null);
        var live = new LiveState(0, 0, 0.0, null, null, NOW, true, status, null, NOW, battery, powered);
        return new AlertPolicy().evaluate(vehicle, live, NOW).changes().get(AlertType.LOW_BATTERY);
    }
}
