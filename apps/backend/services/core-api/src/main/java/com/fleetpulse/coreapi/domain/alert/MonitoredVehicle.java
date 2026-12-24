package com.fleetpulse.coreapi.domain.alert;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Alert settings of a vehicle, the alert types it has open and the planned road of its trip in progress. */
public record MonitoredVehicle(UUID id, UUID accountId, boolean watch, boolean armed, int speedLimit,
                               Set<AlertType> openTypes, @Nullable PlannedRoad road) {
}
