package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface LiveStatePort {
    Optional<LiveState> findLiveState(UUID vehicleId, Instant now);

    default void deleteLiveState(UUID vehicleId) {
        throw new UnsupportedOperationException();
    }
}
