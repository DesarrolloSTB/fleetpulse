package com.fleetpulse.gpsgateway.domain.device;

import java.util.UUID;

/** The vehicle and account associated with a registered tracker. */
public record DeviceIdentity(UUID vehicleId, UUID accountId) {
}
