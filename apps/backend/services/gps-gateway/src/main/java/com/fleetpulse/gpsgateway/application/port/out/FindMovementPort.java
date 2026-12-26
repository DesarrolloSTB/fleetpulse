package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.position.Movement;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface FindMovementPort {
    /** Null for a vehicle that never reported. */
    @Nullable Movement find(UUID vehicleId);
}
