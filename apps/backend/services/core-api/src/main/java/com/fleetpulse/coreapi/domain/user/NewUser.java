package com.fleetpulse.coreapi.domain.user;

import java.util.List;
import java.util.UUID;

/** A driver or vehicle owner as the account admin creates them (FTW-117, FTW-179, US-04). */
public record NewUser(String name, String email, ManagedRole role, boolean canStopEngine,
                      boolean canShareLinks, List<UUID> vehicleIds) {

    public NewUser(String name, String email, ManagedRole role, boolean canStopEngine, List<UUID> vehicleIds) {
        this(name, email, role, canStopEngine, true, vehicleIds);
    }

    /** Only a driver may stop the engine without approval (US-04 #2). */
    public boolean hasValidEnginePermission() {
        return !canStopEngine || role == ManagedRole.DRIVER;
    }
}
