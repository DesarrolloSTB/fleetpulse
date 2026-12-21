package com.fleetpulse.gpsgateway.application.port.out;

import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface TrackerTokenPort {
    Optional<UUID> findVehicleId(String deviceId, @Nullable String token);
}
