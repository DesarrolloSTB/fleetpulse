package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.MonitoredVehicle;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface AlertPort {
    /** Every vehicle with its alert settings and the types it has open. */
    List<MonitoredVehicle> findMonitored();

    /**
     * Saves the decision and announces only the alerts that this call opened or closed. A new alert keeps the
     * place of the live state.
     */
    void apply(MonitoredVehicle vehicle, @Nullable LiveState live, AlertPolicy.Decision decision);

    /** Saves something of one moment, already closed, and announces it. It has no email (FTW-376). */
    void note(UUID accountId, UUID vehicleId, AlertType type, String value, Instant at, LiveState live);

    /** The newest 200 alerts of the vehicles this user can see. */
    List<Alert> findVisible(String subject, boolean onlyActive);

    /** Every alert of those vehicles that started in the range, newest first. */
    List<Alert> findVisibleBetween(String subject, boolean onlyActive, Instant from, Instant to);

    /** Saves the first answer to an alert of a GPS without power, with the name of the user. False when it does not. */
    boolean answer(String subject, UUID alertId, String reason);

    /** Counts alerts of one vehicle in one account grouped by local date of {@code started_at}. */
    Map<LocalDate, Integer> countByVehiclePerDay(
            UUID accountId, UUID vehicleId, Instant from, Instant to, ZoneId zone);
}
