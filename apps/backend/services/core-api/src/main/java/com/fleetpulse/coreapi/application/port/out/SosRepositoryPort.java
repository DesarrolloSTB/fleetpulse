package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Persistence port for SOS alerts and events (FTW-186). */
public interface SosRepositoryPort {

    record VehicleSosContext(
            UUID callerUserId,
            UUID accountId,
            String callerRole,
            Plan accountPlan,
            UUID vehicleId,
            @Nullable UUID driverId,
            @Nullable UUID ownerId,
            String plate) {
    }

    record SavedSos(SosAlert alert, boolean created) {
    }

    Optional<VehicleSosContext> findVehicleContext(String subject, UUID vehicleId);

    Optional<SosAlert> findByClientId(UUID clientId);

    SavedSos saveSos(UUID accountId, UUID vehicleId, @Nullable UUID clientId,
                     double lat, double lon, Instant sentAt, Instant receivedAt);

    Optional<UUID> findAdminUserId(String subject, UUID accountId);

    Optional<SosAlert> findAlertInAccount(UUID accountId, UUID alertId);

    Optional<SosAlert> attendAlert(UUID accountId, UUID alertId, UUID attendedByUserId,
                                   String note, Instant attendedAt);
}
