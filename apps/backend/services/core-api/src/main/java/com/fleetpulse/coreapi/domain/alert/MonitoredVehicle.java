package com.fleetpulse.coreapi.domain.alert;

import java.util.Set;
import java.util.UUID;

/** Alert settings of a vehicle and the alert types it has open. */
public record MonitoredVehicle(UUID id, UUID accountId, boolean watch, boolean armed, int speedLimit,
                               Set<AlertType> openTypes) {
}
