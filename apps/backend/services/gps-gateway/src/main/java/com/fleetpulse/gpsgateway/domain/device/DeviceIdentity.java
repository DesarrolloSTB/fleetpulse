package com.fleetpulse.gpsgateway.domain.device;

import java.util.UUID;

/**
 * A registered tracker: its vehicle, its account with the plan, and its type (GT06, PHONE or OSMAND).
 * {@code backup}: a phone of a vehicle that also has a GPS (FTW-289).
 */
public record DeviceIdentity(UUID vehicleId, UUID accountId, Plan plan, String type, boolean backup) {

    public DeviceIdentity(UUID vehicleId, UUID accountId, Plan plan, String type) {
        this(vehicleId, accountId, plan, type, false);
    }

    public boolean isGps() {
        return !"PHONE".equals(type);
    }
}
