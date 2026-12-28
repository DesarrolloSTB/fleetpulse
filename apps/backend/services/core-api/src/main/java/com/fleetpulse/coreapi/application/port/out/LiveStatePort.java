package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDevices;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface LiveStatePort {
    Optional<LiveState> findLiveState(UUID vehicleId, Instant now);

    /** Empty when no device of the vehicle ever reported. */
    default Optional<VehicleDevices> findDevices(UUID vehicleId, Instant now) {
        return Optional.empty();
    }

    default void deleteLiveState(UUID vehicleId) {
        throw new UnsupportedOperationException();
    }
}
