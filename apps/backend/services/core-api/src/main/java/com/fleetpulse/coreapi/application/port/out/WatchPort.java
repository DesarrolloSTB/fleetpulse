package com.fleetpulse.coreapi.application.port.out;

import java.util.UUID;

/** Watch of a parked vehicle (FTW-313). */
public interface WatchPort {
    /** False when the user is not its admin or its owner, or when the vehicle has no GPS. */
    boolean save(String subject, UUID vehicleId, boolean on);
}
