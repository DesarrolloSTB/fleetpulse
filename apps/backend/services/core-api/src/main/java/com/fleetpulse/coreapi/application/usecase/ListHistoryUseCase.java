package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase.HistoryRejected;
import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase.Reason;
import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** All the trips and alerts of a range of Guayaquil days inside the plan, for the Excel file (FTW-282). */
public record ListHistoryUseCase(UserProfilePort profiles, TripPort trips, AlertPort alerts, Clock clock) {

    public List<Trip> trips(String subject, @Nullable String status, @Nullable LocalDate from, @Nullable LocalDate to) {
        if (!allowed(subject, from, to).plan().allowsUserManagement()) {
            throw new TripRejected(TripRejected.Reason.PLAN_NOT_ALLOWED);
        }
        return trips.listBetween(subject, status, midnight(from), midnight(to.plusDays(1)));
    }

    public List<Alert> alerts(String subject, boolean onlyActive, @Nullable LocalDate from, @Nullable LocalDate to) {
        allowed(subject, from, to);
        return alerts.findVisibleBetween(subject, onlyActive, midnight(from), midnight(to.plusDays(1)));
    }

    private UserProfile allowed(String subject, @Nullable LocalDate from, @Nullable LocalDate to) {
        var user = profiles.findBySubject(subject).orElseThrow(() -> new HistoryRejected(Reason.NO_ACCOUNT));
        if (!"ACCOUNT_ADMIN".equals(user.role()) && !"VEHICLE_OWNER".equals(user.role())) {
            throw new HistoryRejected(Reason.HISTORY_FORBIDDEN);
        }
        var today = LocalDate.now(clock.withZone(VehicleStatsCalculator.ZONE));
        if (from == null || to == null || from.isAfter(to) || to.isAfter(today)) {
            throw new HistoryRejected(Reason.INVALID_HISTORY_RANGE);
        }
        if (from.isBefore(today.minusDays(user.plan().historyDays() - 1L))) {
            throw new HistoryRejected(Reason.HISTORY_OUTSIDE_PLAN);
        }
        return user;
    }

    private static Instant midnight(LocalDate day) {
        return day.atStartOfDay(VehicleStatsCalculator.ZONE).toInstant();
    }
}
