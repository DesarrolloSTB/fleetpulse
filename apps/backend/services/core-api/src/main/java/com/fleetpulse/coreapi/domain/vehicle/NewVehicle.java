package com.fleetpulse.coreapi.domain.vehicle;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A vehicle and its GPS device as the account admin registers or updates them (FTW-116, FTW-192). */
public record NewVehicle(
        String plate,
        VehicleType type,
        String model,
        @Nullable UUID driverId,
        List<UUID> ownerIds,
        @Nullable String imei,
        String deviceType,
        @Nullable Integer speedLimit) {

    public NewVehicle(String plate, VehicleType type, String model, @Nullable UUID driverId,
                      List<UUID> ownerIds, @Nullable String imei, String deviceType) {
        this(plate, type, model, driverId, ownerIds, imei, deviceType, null);
    }

    public NewVehicle {
        ownerIds = List.copyOf(ownerIds);
        imei = (imei == null || imei.isBlank()) ? null : imei.trim();
    }

    /** True when an IMEI is assigned to the vehicle. */
    public boolean hasImei() {
        return imei != null;
    }

    /** True for a GPS device: it needs a paid GPS slot, a phone does not. */
    public boolean isGps() {
        return !"PHONE".equals(deviceType);
    }

    /** A vehicle without IMEI waits for installation; entering an IMEI marks it installed. */
    public String installationStatus() {
        return hasImei() ? "INSTALLED" : "PENDING";
    }
}
