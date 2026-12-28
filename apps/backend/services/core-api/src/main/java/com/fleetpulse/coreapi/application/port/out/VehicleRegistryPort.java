package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Stores and updates vehicles and answers the checks needed before saving one. */
public interface VehicleRegistryPort {
    int countByAccount(UUID accountId);

    /** Vehicles with a GPS device, any type but PHONE; they cost more than a phone vehicle. */
    int countGpsByAccount(UUID accountId, @Nullable UUID excludeVehicleId);

    boolean plateExistsInAccount(UUID accountId, String plate, @Nullable UUID excludeVehicleId);

    boolean imeiExists(String imei, @Nullable UUID excludeVehicleId);

    boolean isUserOfAccount(UUID userId, UUID accountId);

    boolean driverHasAnotherVehicle(UUID driverId, @Nullable UUID excludeVehicleId);

    boolean existsInAccount(UUID vehicleId, UUID accountId);

    default boolean hasBlockingTrips(UUID vehicleId) {
        throw new UnsupportedOperationException();
    }

    default boolean hasOpenSos(UUID vehicleId) {
        throw new UnsupportedOperationException();
    }

    <T> T withLockedAccount(UUID accountId, Supplier<T> work);

    VehicleSummary save(UUID accountId, NewVehicle vehicle);

    VehicleSummary update(UUID accountId, UUID vehicleId, NewVehicle vehicle);

    default boolean archive(UUID accountId, UUID vehicleId) {
        throw new UnsupportedOperationException();
    }

    default Optional<VehicleSummary> restore(UUID accountId, UUID vehicleId) {
        throw new UnsupportedOperationException();
    }
}
