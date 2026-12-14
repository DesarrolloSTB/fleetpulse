package com.fleetpulse.coreapi.domain.vehicle;

import java.util.UUID;

public record VehicleSummary(
        UUID id,
        String plate,
        String model,
        UUID driverId,
        UUID ownerId,
        GpsDeviceInfo device) {
}
