package com.fleetpulse.coreapi.domain.zone;

import java.util.UUID;

/** A vehicle of an account with zones. */
public record TrackedVehicle(UUID id, UUID accountId) {
}
