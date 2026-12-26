package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.WatchPort;
import java.util.UUID;

/** Turns the watch of a vehicle on or off (FTW-313). False when the user cannot do it. */
public class WatchVehicleUseCase {
    private final WatchPort watches;

    public WatchVehicleUseCase(WatchPort watches) {
        this.watches = watches;
    }

    public boolean execute(String subject, UUID vehicleId, boolean on) {
        return watches.save(subject, vehicleId, on);
    }
}
