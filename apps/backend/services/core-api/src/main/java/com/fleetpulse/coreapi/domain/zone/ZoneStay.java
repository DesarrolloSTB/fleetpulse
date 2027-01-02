package com.fleetpulse.coreapi.domain.zone;

import java.time.Instant;

/** The zone where a vehicle is now, and since when. */
public record ZoneStay(String name, Instant since) {
}
