package com.fleetpulse.coreapi.domain.vehicle;

import java.time.LocalDate;

public record VehicleDailyStats(
        LocalDate date,
        double distanceKm,
        double movingMinutes,
        double maxSpeedKmh,
        int alertCount) {
}
