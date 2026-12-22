package com.fleetpulse.coreapi.domain.vehicle;

/** Vehicle categories supported by FleetPulse (FTW-192). */
public enum VehicleType {
    CAR,
    PICKUP,
    TRUCK,
    BUS,
    MOTORCYCLE;

    /** Limit in km/h of a vehicle without its own (FTW-197). */
    public int defaultSpeedLimit() {
        return this == TRUCK ? 70 : 90;
    }
}
