package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record VehicleSummary(
        UUID id,
        String plate,
        VehicleType type,
        String model,
        @Nullable UUID driverId,
        @Nullable String driverName,
        @Nullable String driverPhone,
        @Nullable UUID ownerId,
        GpsDeviceInfo device,
        @Nullable Instant watchSince,
        int speedLimit,
        VehicleState state,
        @Nullable Instant archivedAt) {

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            @Nullable UUID ownerId,
            GpsDeviceInfo device) {
        this(id, plate, type, model, driverId, null, null, ownerId, device,
                null, type.defaultSpeedLimit(), VehicleState.ACTIVE, null);
    }

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            @Nullable String driverName,
            @Nullable String driverPhone,
            @Nullable UUID ownerId,
            GpsDeviceInfo device) {
        this(id, plate, type, model, driverId, driverName, driverPhone, ownerId, device,
                null, type.defaultSpeedLimit(), VehicleState.ACTIVE, null);
    }

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            @Nullable UUID ownerId,
            GpsDeviceInfo device,
            @Nullable Instant watchSince,
            int speedLimit) {
        this(id, plate, type, model, driverId, null, null, ownerId, device,
                watchSince, speedLimit, VehicleState.ACTIVE, null);
    }

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            @Nullable String driverName,
            @Nullable String driverPhone,
            @Nullable UUID ownerId,
            GpsDeviceInfo device,
            @Nullable Instant watchSince,
            int speedLimit) {
        this(id, plate, type, model, driverId, driverName, driverPhone, ownerId, device,
                watchSince, speedLimit, VehicleState.ACTIVE, null);
    }
}
