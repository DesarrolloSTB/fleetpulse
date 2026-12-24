package com.fleetpulse.coreapi.domain.alert;

import com.fleetpulse.coreapi.domain.trip.LineString;
import java.util.UUID;

/** The planned road of the route in progress, and if the vehicle was already on it (FTW-251). */
public record PlannedRoad(UUID routeId, LineString line, boolean reached) {
}
