package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDailyStats;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/** Computes daily vehicle statistics over a clipped Guayaquil date range (FTW-188). */
public record GetVehicleStatsUseCase(
        UserProfilePort profiles,
        VehicleCatalogPort vehicles,
        VehicleHistoryPort history,
        AlertPort alerts,
        Clock clock) {

    private static final ZoneId ZONE = VehicleStatsCalculator.ZONE;

    public List<VehicleDailyStats> execute(String subject, UUID vehicle, LocalDate from, LocalDate to) {
        var profile = profiles.findBySubject(subject).orElseThrow(() -> new StatsRejected(Reason.NO_ACCOUNT));
        if (!"ACCOUNT_ADMIN".equals(profile.role()) && !"VEHICLE_OWNER".equals(profile.role())) {
            throw new StatsRejected(Reason.STATS_FORBIDDEN);
        }
        if (vehicles.findVisibleById(subject, vehicle).isEmpty()) {
            throw new StatsRejected(Reason.VEHICLE_NOT_FOUND);
        }
        if (from == null || to == null || from.isAfter(to)) {
            throw new StatsRejected(Reason.INVALID_STATS_RANGE);
        }

        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate oldestAllowed = today.minusDays(profile.plan().historyDays() - 1L);
        LocalDate clippedFrom = from.isBefore(oldestAllowed) ? oldestAllowed : from;
        LocalDate clippedTo = to.isAfter(today) ? today : to;
        if (clippedFrom.isAfter(clippedTo)) {
            return List.of();
        }

        Instant fromInstant = clippedFrom.atStartOfDay(ZONE).toInstant();
        Instant toExclusive = clippedTo.plusDays(1).atStartOfDay(ZONE).toInstant();
        Instant effectiveTo = toExclusive.isAfter(now) ? now.plusMillis(1) : toExclusive;

        var calculator = new VehicleStatsCalculator();
        history.stream(profile.accountId(), vehicle, fromInstant, effectiveTo, now, calculator::accept);
        alerts.countByVehiclePerDay(profile.accountId(), vehicle, fromInstant, effectiveTo, ZONE)
                .forEach(calculator::addAlerts);
        return calculator.result();
    }

    public enum Reason {
        NO_ACCOUNT, STATS_FORBIDDEN, VEHICLE_NOT_FOUND, INVALID_STATS_RANGE
    }

    public static final class StatsRejected extends RuntimeException {
        public final Reason reason;

        public StatsRejected(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }
    }
}
