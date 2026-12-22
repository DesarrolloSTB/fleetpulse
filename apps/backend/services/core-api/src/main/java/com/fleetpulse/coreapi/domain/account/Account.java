package com.fleetpulse.coreapi.domain.account;

import java.util.UUID;

/** The account of a user, with the plan, status and paid vehicles that decide what it may do (FTW-116, FTW-77). */
public record Account(UUID id, Plan plan, AccountStatus status, int phoneVehicles, int gpsVehicles) {

    /** Vehicles the admin paid for; one more needs a subscription change (FTW-77). */
    public int paidVehicles() {
        return phoneVehicles + gpsVehicles;
    }
}
