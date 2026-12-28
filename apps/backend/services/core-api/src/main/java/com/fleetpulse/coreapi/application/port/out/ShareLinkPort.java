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

    /**
     * {@code createdBy} is the {@code user_profile} id; null means a link of the account (treated as an admin link).
     * {@code untilRoute} is the trip whose arrival ends the link (FTW-346).
     */
    default VehicleShareLink save(UUID vehicleId, String token, Instant expiresAt, @Nullable UUID createdBy,
                                  @Nullable UUID untilRoute) {
        throw new UnsupportedOperationException();
    }

    /** The trip of now of a vehicle, or else its next one. */
    default Optional<UUID> findOpenRoute(UUID vehicleId) {
        return Optional.empty();
    }

    /** The links that work now. {@code createdBy} asks only for the ones of that user. */
    default List<VehicleShareLink> listActiveByVehicle(UUID vehicleId, Instant now, @Nullable UUID createdBy) {
        return List.of();
    }

    default boolean revoke(UUID vehicleId, UUID linkId, @Nullable UUID createdBy) {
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
