package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Stores and updates vehicles and answers the checks needed before saving one. */
public interface VehicleRegistryPort {
    int countByAccount(UUID accountId);

    /** Vehicles with a GPS device, any type but PHONE; they cost more than a phone vehicle. */
    int countGpsByAccount(UUID accountId, @Nullable UUID excludeVehicleId);

    boolean plateExistsInAccount(UUID accountId, String plate);

    boolean plateExistsInAccountExcluding(UUID accountId, String plate, UUID excludeVehicleId);

    boolean imeiExists(String imei);

    boolean imeiExistsExcluding(String imei, UUID excludeVehicleId);

    boolean isUserOfAccount(UUID userId, UUID accountId);

    boolean driverHasAnotherVehicle(UUID driverId, @Nullable UUID excludeVehicleId);

    boolean existsInAccount(UUID vehicleId, UUID accountId);

    <T> T withLockedAccount(UUID accountId, Supplier<T> work);

    VehicleSummary save(UUID accountId, NewVehicle vehicle);

    VehicleSummary update(UUID accountId, UUID vehicleId, NewVehicle vehicle);
}
