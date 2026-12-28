package com.fleetpulse.coreapi.domain.vehicle;

import org.jspecify.annotations.Nullable;

/** The devices are null when none reported, or when the phone is the only device of the vehicle (FTW-353). */
public record VehicleWithLiveState(
        VehicleSummary vehicle, @Nullable LiveState live, @Nullable VehicleDevices devices) {

    public VehicleWithLiveState(VehicleSummary vehicle, @Nullable LiveState live) {
        this(vehicle, live, null);
    }
}
