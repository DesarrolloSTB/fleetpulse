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
        GpsDeviceInfo device,
        boolean watch,
        int speedLimit) {

    public VehicleSummary(UUID id, String plate, VehicleType type, String model, @Nullable UUID driverId,
                          @Nullable UUID ownerId, GpsDeviceInfo device) {
        this(id, plate, type, model, driverId, ownerId, device, false, type.defaultSpeedLimit());
    }
}
