package com.fleetpulse.coreapi.domain.place;

import org.jspecify.annotations.Nullable;

/** A place that a person can choose after a search. The street, city and province tell it from another with the same name. */
public record FoundPlace(String name, @Nullable String street, @Nullable String city, @Nullable String province,
                         double lat, double lon) {
}
