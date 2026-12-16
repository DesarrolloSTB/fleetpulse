package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShareLinkPort {
    Optional<ShareLink> findByToken(String token);

    default VehicleShareLink save(UUID vehicleId, String token, Instant expiresAt) {
        throw new UnsupportedOperationException();
    }

    default List<VehicleShareLink> listActiveByVehicle(UUID vehicleId, Instant now) {
        return List.of();
    }

    default boolean revoke(UUID vehicleId, UUID linkId) {
        return false;
    }
}
