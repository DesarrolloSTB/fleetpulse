package com.fleetpulse.coreapi.domain.user;

import java.util.List;
import java.util.UUID;

/** A driver or vehicle owner of an account, with the vehicles they drive or own. */
public record ManagedUser(UUID id, String name, String email, ManagedRole role, boolean canStopEngine,
                          boolean canShareLinks, List<UUID> vehicleIds) {

    public ManagedUser(UUID id, String name, String email, ManagedRole role, boolean canStopEngine,
                       List<UUID> vehicleIds) {
        this(id, name, email, role, canStopEngine, true, vehicleIds);
    }
}
