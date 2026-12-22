package com.fleetpulse.assistant.domain.assistant;

import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ClosedAlert(UUID eventId, UUID accountId, String plate, String type,
        @Nullable String value, String startedAt, String closedAt, @Nullable String place) {

    public String text() {
        String kind = type.toLowerCase(Locale.ROOT).replace('_', ' ');
        String reading = value == null || value.isBlank() ? "" : ", value " + value;
        String location = place == null || place.isBlank() ? "" : " at " + place;
        return "%s: %s alert%s%s, starting %s and closing %s."
                .formatted(plate, kind, reading, location, startedAt, closedAt);
    }
}
