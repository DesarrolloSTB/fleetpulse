package com.fleetpulse.coreapi.domain.zone;

import java.time.Instant;
import java.util.UUID;

/** A vehicle inside a zone. It is confirmed with the second position in a row. */
public record ZoneVisit(UUID zoneId, UUID vehicleId, Instant enteredAt, boolean confirmed) {
}
