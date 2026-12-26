package com.fleetpulse.gpsgateway.domain.device;

import org.jspecify.annotations.Nullable;

/**
 * What a device says about itself without a position. Each value is null when the device does not report it:
 * a phone knows its battery (percent), but not the engine or the power of the vehicle.
 */
public record DeviceStatus(@Nullable Boolean ignition, @Nullable Integer battery, @Nullable Boolean powered,
                           @Nullable Signal mobileSignal, @Nullable Signal gpsSignal) {

    public DeviceStatus(@Nullable Boolean ignition, @Nullable Integer battery, @Nullable Boolean powered) {
        this(ignition, battery, powered, null, null);
    }

    /** The tracker has internet, but it does not see the satellites. */
    public static DeviceStatus withoutSatellites(Boolean ignition) {
        return new DeviceStatus(ignition, null, null, null, Signal.NONE);
    }
}
