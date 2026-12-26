package com.fleetpulse.coreapi.domain.alert;

import com.fleetpulse.coreapi.domain.trip.LineString;
import java.util.List;
import java.util.UUID;

/** The roads that the route in progress can take (FTW-335), and if the vehicle was already on one (FTW-251). */
public record PlannedRoad(UUID routeId, List<LineString> lines, boolean reached) {
}
