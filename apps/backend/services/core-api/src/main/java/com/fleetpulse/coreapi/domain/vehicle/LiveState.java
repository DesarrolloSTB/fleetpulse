package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Instant;

public record LiveState(double lat, double lon, Double speed, Double heading, Instant recordedAt, boolean online) {
}
