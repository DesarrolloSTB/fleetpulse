package com.fleetpulse.gpsgateway.domain.device;

import org.jspecify.annotations.Nullable;

/**
 * What a device says about itself without a position. Each value is null when the device does not report it:
 * a phone knows its battery (percent), but not the engine or the power of the vehicle.
 */
public record DeviceStatus(@Nullable Boolean ignition, @Nullable Integer battery, @Nullable Boolean powered) {
}
