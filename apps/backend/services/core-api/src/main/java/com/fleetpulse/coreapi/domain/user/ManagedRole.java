package com.fleetpulse.coreapi.domain.user;

import java.util.Arrays;
import java.util.Optional;

/** Roles an account admin may give to the users they create (US-04, FTW-201). Same names as Keycloak. */
public enum ManagedRole {
    ACCOUNT_ADMIN,
    DRIVER,
    VEHICLE_OWNER;

    public static Optional<ManagedRole> from(String role) {
        return Arrays.stream(values()).filter(r -> r.name().equals(role)).findFirst();
    }
}
