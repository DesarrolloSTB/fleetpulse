package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Instant;

/** Whether a vehicle moves, and since when (FTW-314). The gps-gateway decides it. */
public record Movement(boolean moving, Instant since) {
}
