package com.fleetpulse.coreapi.domain.tracking;

import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A customer tracking link ({@code share_link}) with the vehicle it shows. {@code tripStatus} is
 * {@code null} for a {@code VEHICLE} link, and so is {@code route}, the planned path. {@code personal} is {@code null} for the link of a
 * customer, and for a private link from before FTW-346: it still shows only the vehicle.
 */
public record ShareLink(String kind, UUID vehicleId, String plate, VehicleType vehicleType, @Nullable String tripStatus,
                        Instant expiresAt, boolean revoked, @Nullable Instant startedAt, @Nullable Instant arrivedAt,
                        @Nullable String route, @Nullable PrivateLink personal) {
    public ShareLink(String kind, UUID vehicleId, String plate, VehicleType vehicleType, @Nullable String tripStatus,
                     Instant expiresAt, boolean revoked) {
        this(kind, vehicleId, plate, vehicleType, tripStatus, expiresAt, revoked, null, null, null, null);
    }

    /** An older position belongs to the route of another customer. */
    public boolean shows(Instant recordedAt) {
        return startedAt == null || !recordedAt.isBefore(startedAt);
    }

    /** Why a link no longer works, or {@code null} while it is valid at {@code now}. */
    public @Nullable Unavailable unavailableAt(Instant now) {
        if (revoked) {
            return Unavailable.LINK_REVOKED;
        }
        if (!now.isBefore(expiresAt)) {
            return Unavailable.LINK_EXPIRED;
        }
        if ("ENDED".equals(tripStatus)) {
            return Unavailable.TRIP_ENDED;
        }
        return null;
    }

    /** The {@code code} of the 410 Gone error (contract {@code components.yaml#/responses/Gone}). */
    public enum Unavailable { LINK_REVOKED, LINK_EXPIRED, TRIP_ENDED }
}
