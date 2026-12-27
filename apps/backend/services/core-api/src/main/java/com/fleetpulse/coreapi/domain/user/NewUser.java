package com.fleetpulse.coreapi.domain.user;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A user as the account admin creates or updates them (FTW-117, FTW-179, FTW-201, US-04). */
public record NewUser(String name, String email, ManagedRole role, @Nullable String phone,
                      boolean canStopEngine, Permissions permissions, List<UUID> vehicleIds) {

    public NewUser(String name, String email, ManagedRole role, @Nullable String phone, boolean canStopEngine,
                   boolean canShareLinks, List<UUID> vehicleIds) {
        this(name, email, role, phone, canStopEngine,
                new Permissions(canShareLinks, canShareLinks, false, false), vehicleIds);
    }

    public NewUser(String name, String email, ManagedRole role, boolean canStopEngine,
                   boolean canShareLinks, List<UUID> vehicleIds) {
        this(name, email, role, null, canStopEngine, canShareLinks, vehicleIds);
    }

    public NewUser(String name, String email, ManagedRole role, boolean canStopEngine, List<UUID> vehicleIds) {
        this(name, email, role, null, canStopEngine, true, vehicleIds);
    }

    /** Only a driver may stop the engine without approval (US-04 #2). */
    public boolean hasValidEnginePermission() {
        return !canStopEngine || role == ManagedRole.DRIVER;
    }

    /** Phone is required for a driver; optional for an admin or vehicle owner (FTW-201). */
    public boolean hasValidPhone() {
        return role != ManagedRole.DRIVER || (phone != null && !phone.isBlank());
    }

    /** A driver has at most one vehicle at a time; a vehicle owner can have several (FTW-201). */
    public boolean hasValidVehicleCount() {
        return role != ManagedRole.DRIVER || vehicleIds.size() <= 1;
    }
}
