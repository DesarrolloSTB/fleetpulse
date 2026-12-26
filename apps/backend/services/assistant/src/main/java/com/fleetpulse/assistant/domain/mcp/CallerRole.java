package com.fleetpulse.assistant.domain.mcp;

import java.util.Optional;

/** Caller roles permitted to invoke read-only fleet assistant tools, matching REST visibility. */
public enum CallerRole {
    ACCOUNT_ADMIN,
    VEHICLE_OWNER,
    DRIVER;

    public static Optional<CallerRole> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(CallerRole.valueOf(value));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}
