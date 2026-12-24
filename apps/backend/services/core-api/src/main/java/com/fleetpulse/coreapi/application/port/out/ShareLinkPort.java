package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface ShareLinkPort {
    Optional<ShareLink> findByToken(String token);

    /** {@code createdBy} is the {@code user_profile} id; null means a link of the account (treated as an admin link). */
    default VehicleShareLink save(UUID vehicleId, String token, Instant expiresAt, @Nullable UUID createdBy) {
        throw new UnsupportedOperationException();
    }

    default List<VehicleShareLink> listActiveByVehicle(UUID vehicleId, Instant now) {
        return List.of();
    }

    default boolean revoke(UUID vehicleId, UUID linkId) {
        return false;
    }

    /** Revokes active VEHICLE links of non-admin creators in {@code accountId} who lost the vehicle or sharing permission. */
    default int revokeIneligibleVehicleLinks(UUID accountId) {
        throw new UnsupportedOperationException();
    }

    /** Revokes active VEHICLE links created by {@code userId} (if non-admin) before deleting their profile. */
    default int revokeByCreatorBeforeDelete(UUID accountId, UUID userId) {
        throw new UnsupportedOperationException();
    }
}
