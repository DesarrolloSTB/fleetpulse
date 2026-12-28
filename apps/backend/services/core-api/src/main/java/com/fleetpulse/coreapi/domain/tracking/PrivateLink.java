package com.fleetpulse.coreapi.domain.tracking;

import java.time.Instant;
import java.util.UUID;

/**
 * What only a private link has (FTW-346). Nobody sees the way of the vehicle from before {@code createdAt}.
 * {@code untilArrival} says that it ends when a trip arrives.
 */
public record PrivateLink(UUID accountId, Instant createdAt, boolean untilArrival) {
}
