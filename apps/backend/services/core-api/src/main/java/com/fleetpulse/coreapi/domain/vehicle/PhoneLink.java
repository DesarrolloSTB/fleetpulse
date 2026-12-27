package com.fleetpulse.coreapi.domain.vehicle;

import org.jspecify.annotations.Nullable;

/** Only one phone at a time is the GPS of a vehicle (FTW-344). {@code linkedBy} is null when there is none. */
public record PhoneLink(@Nullable String linkedBy) {
}
