package com.fleetpulse.coreapi.domain.user;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A user of an account (admin, vehicle owner or driver), with the vehicles they drive or own. */
public record ManagedUser(UUID id, String name, String email, ManagedRole role, @Nullable String phone,
                          boolean isMainAdmin, boolean canStopEngine, Permissions permissions,
                          List<UUID> vehicleIds) {

    public ManagedUser(UUID id, String name, String email, ManagedRole role, @Nullable String phone,
                       boolean isMainAdmin, boolean canStopEngine, boolean canShareLinks, List<UUID> vehicleIds) {
        this(id, name, email, role, phone, isMainAdmin, canStopEngine,
                new Permissions(canShareLinks, canShareLinks, false, false), vehicleIds);
    }

    public ManagedUser(UUID id, String name, String email, ManagedRole role, boolean canStopEngine,
                       boolean canShareLinks, List<UUID> vehicleIds) {
        this(id, name, email, role, null, false, canStopEngine, canShareLinks, vehicleIds);
    }

    public ManagedUser(UUID id, String name, String email, ManagedRole role, boolean canStopEngine,
                       List<UUID> vehicleIds) {
        this(id, name, email, role, null, false, canStopEngine, true, vehicleIds);
    }
}
