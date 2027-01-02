package com.fleetpulse.coreapi.domain.vehicle;

import com.fleetpulse.coreapi.domain.zone.ZoneStay;
import java.time.Instant;
import java.util.List;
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
        List<UUID> ownerIds,
        GpsDeviceInfo device,
        @Nullable Instant watchSince,
        int speedLimit,
        VehicleState state,
        @Nullable Instant archivedAt,
        @Nullable ZoneStay zone) {

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            List<UUID> ownerIds,
            GpsDeviceInfo device) {
        this(id, plate, type, model, driverId, null, null, ownerIds, device,
                null, type.defaultSpeedLimit(), VehicleState.ACTIVE, null, null);
    }

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            @Nullable String driverName,
            @Nullable String driverPhone,
            List<UUID> ownerIds,
            GpsDeviceInfo device) {
        this(id, plate, type, model, driverId, driverName, driverPhone, ownerIds, device,
                null, type.defaultSpeedLimit(), VehicleState.ACTIVE, null, null);
    }

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            List<UUID> ownerIds,
            GpsDeviceInfo device,
            @Nullable Instant watchSince,
            int speedLimit) {
        this(id, plate, type, model, driverId, null, null, ownerIds, device,
                watchSince, speedLimit, VehicleState.ACTIVE, null, null);
    }

    public VehicleSummary(
            UUID id,
            String plate,
            VehicleType type,
            String model,
            @Nullable UUID driverId,
            @Nullable String driverName,
            @Nullable String driverPhone,
            List<UUID> ownerIds,
            GpsDeviceInfo device,
            @Nullable Instant watchSince,
            int speedLimit) {
        this(id, plate, type, model, driverId, driverName, driverPhone, ownerIds, device,
                watchSince, speedLimit, VehicleState.ACTIVE, null, null);
    }
}
