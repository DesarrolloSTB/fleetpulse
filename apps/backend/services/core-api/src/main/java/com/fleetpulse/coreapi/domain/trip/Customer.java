package com.fleetpulse.coreapi.domain.trip;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Shipment recipient managed by an account admin. */
public record Customer(
        UUID id,
        UUID accountId,
        String name,
        @Nullable String email,
        @Nullable String phone) {
}
