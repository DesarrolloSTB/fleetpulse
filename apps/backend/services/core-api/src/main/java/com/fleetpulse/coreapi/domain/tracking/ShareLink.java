package com.fleetpulse.coreapi.domain.tracking;

import java.time.Instant;
import java.util.UUID;

/**
 * A customer tracking link ({@code share_link}) with the vehicle it shows. {@code tripStatus} is
 * {@code null} for a {@code VEHICLE} link.
 */
public record ShareLink(String kind, UUID vehicleId, String plate, String tripStatus,
                        Instant expiresAt, boolean revoked) {

    /** Why a link no longer works, or {@code null} while it is valid at {@code now}. */
    public Unavailable unavailableAt(Instant now) {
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
