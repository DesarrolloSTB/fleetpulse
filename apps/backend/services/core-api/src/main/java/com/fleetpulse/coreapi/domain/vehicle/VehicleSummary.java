package com.fleetpulse.coreapi.domain.vehicle;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VehicleSummary(
        UUID id,
        String plate,
        VehicleType type,
        String model,
        @Nullable UUID driverId,
        @Nullable UUID ownerId,
        GpsDeviceInfo device) {
}
