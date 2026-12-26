package com.fleetpulse.coreapi.domain.place;

import org.jspecify.annotations.Nullable;

/** Where a position is, in words. The map service does not know every part of every place. */
public record Address(@Nullable String street, @Nullable String nearPlace, @Nullable String city) {
    public static final Address UNKNOWN = new Address(null, null, null);
}
