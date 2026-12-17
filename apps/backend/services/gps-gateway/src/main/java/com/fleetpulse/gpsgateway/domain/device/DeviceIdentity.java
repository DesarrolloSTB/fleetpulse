package com.fleetpulse.gpsgateway.domain.device;

import java.util.UUID;

/** A registered tracker: its vehicle, its account with the plan, and its type (GT06, PHONE or OSMAND). */
public record DeviceIdentity(UUID vehicleId, UUID accountId, Plan plan, String type) {
}
