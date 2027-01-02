package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

public record VehicleDailyStats(
        LocalDate date,
        double distanceKm,
        double movingMinutes,
        @Nullable Double idleMinutes,
        double maxSpeedKmh,
        int alertCount,
        boolean hasPositions,
        @Nullable Instant firstStartAt,
        @Nullable Instant lastStopAt) {
}
