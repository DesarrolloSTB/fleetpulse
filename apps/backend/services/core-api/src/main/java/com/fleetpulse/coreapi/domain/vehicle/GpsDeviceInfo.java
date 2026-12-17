package com.fleetpulse.coreapi.domain.vehicle;

import org.jspecify.annotations.Nullable;

public record GpsDeviceInfo(@Nullable String imei, String type, String installationStatus) {
}
