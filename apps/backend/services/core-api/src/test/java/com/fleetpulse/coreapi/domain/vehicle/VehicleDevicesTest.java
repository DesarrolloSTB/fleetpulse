package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class VehicleDevicesTest {
    private static final Instant NOW = Instant.parse("2026-12-28T16:00:00Z");

    @Test
    void aParkedGpsRestsAndIsStillOn() {
        var devices = devices(ago(39), ago(70), true, ago(1), null);

        assertThat(devices.gps()).isEqualTo(new DeviceReport(ago(39), true));
        assertThat(devices.phone()).isEqualTo(new DeviceReport(ago(1), true));
        assertThat(devices.phoneGivesLocation()).isFalse();
        assertThat(devices(ago(41), ago(70), true, null, null).gps().on()).isFalse();
    }

    @Test
    void withTheEngineOnOnlyALocationCounts() {
        assertThat(devices(ago(0), ago(1), false, null, null).gps().on()).isTrue();
        assertThat(devices(ago(0), ago(3), false, null, null).gps()).isEqualTo(new DeviceReport(ago(3), false));
    }

    @Test
    void thePhoneGivesTheLocationUntilTheGpsHasANewerOne() {
        assertThat(devices(ago(9), ago(9), false, ago(0), ago(0)).phoneGivesLocation()).isTrue();
        assertThat(devices(ago(0), ago(0), false, ago(0), ago(1)).phoneGivesLocation()).isFalse();
        assertThat(devices(null, null, false, ago(0), ago(0)))
                .isEqualTo(new VehicleDevices(null, new DeviceReport(ago(0), true), true, true));
    }

    @Test
    void aPhoneLosesItsSignalInFiveMinutesAndIsForgottenInADay() {
        assertThat(devices(ago(0), ago(0), true, ago(6), null).phone().on()).isFalse();
        assertThat(devices(ago(0), ago(0), true, ago(24 * 60 + 1), null).phone()).isNull();
        assertThat(devices(ago(0), ago(0), true, null, null).phone()).isNull();
    }

    private static VehicleDevices devices(@Nullable Instant gps, @Nullable Instant fix, boolean engineOff,
            @Nullable Instant phone, @Nullable Instant cover) {
        return VehicleDevices.of(gps, fix, engineOff, phone, true, cover, NOW);
    }

    private static Instant ago(int minutes) {
        return NOW.minusSeconds(minutes * 60L);
    }
}
