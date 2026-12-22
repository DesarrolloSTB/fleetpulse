package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

public record GetVehicleHistoryUseCase(UserProfilePort profiles, VehicleCatalogPort vehicles,
                                       VehicleHistoryPort history, Clock clock) {
    // A normal phone day has 8,640 points. Leave room for extra captures.
    static final int MAX_POINTS = 10_000;
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");

    public List<HistoryPoint> execute(String subject, UUID vehicle, Instant from, Instant to) {
        var profile = profiles.findBySubject(subject).orElseThrow(() -> new HistoryRejected(Reason.NO_ACCOUNT));
        if (!"ACCOUNT_ADMIN".equals(profile.role()) && !"VEHICLE_OWNER".equals(profile.role())) {
            throw new HistoryRejected(Reason.HISTORY_FORBIDDEN);
        }
        if (vehicles.findVisibleById(subject, vehicle).isEmpty()) {
            throw new HistoryRejected(Reason.VEHICLE_NOT_FOUND);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        var today = now.atZone(ZONE).toLocalDate();
        from = from.truncatedTo(ChronoUnit.MILLIS);
        to = to.truncatedTo(ChronoUnit.MILLIS);
        if (!from.isBefore(to) || from.isAfter(now) || to.isAfter(today.plusDays(1).atStartOfDay(ZONE).toInstant())) {
            throw new HistoryRejected(Reason.INVALID_HISTORY_RANGE);
        }
        var oldest = today.minusDays(profile.plan().historyDays() - 1).atStartOfDay(ZONE);
        if (from.isBefore(oldest.toInstant())) {
            throw new HistoryRejected(Reason.HISTORY_OUTSIDE_PLAN);
        }
        var points = history.read(profile.accountId(), vehicle, from, to.isAfter(now) ? now.plusMillis(1) : to,
                now, MAX_POINTS + 1);
        if (points.size() > MAX_POINTS) {
            throw new HistoryRejected(Reason.HISTORY_RANGE_TOO_LARGE);
        }
        return points;
    }

    public enum Reason {
        NO_ACCOUNT, HISTORY_FORBIDDEN, VEHICLE_NOT_FOUND, INVALID_HISTORY_RANGE, HISTORY_OUTSIDE_PLAN, HISTORY_RANGE_TOO_LARGE
    }

    public static final class HistoryRejected extends RuntimeException {
        public final Reason reason;

        public HistoryRejected(Reason reason) {
            super(reason.name());
            this.reason = reason;
        }
    }
}
