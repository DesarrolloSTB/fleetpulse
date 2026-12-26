package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.SavedSos;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.domain.sos.VehicleSosContext;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Persistence port for SOS alerts and events (FTW-186). */
public interface SosRepositoryPort {

    Optional<VehicleSosContext> findVehicleContext(String subject, UUID vehicleId);

    Optional<SavedSos> findByClientId(UUID vehicleId, UUID clientId);

    SavedSos saveSos(UUID accountId, UUID vehicleId, @Nullable UUID clientId,
                     @Nullable Double lat, @Nullable Double lon, @Nullable Instant positionAt, Instant sentAt, Instant receivedAt);

    /** Opens the alert of each SOS that gps-gateway saved, and returns how many it opened (FTW-287). */
    int openWaitingSos(int limit);

    Optional<UUID> findAdminUserId(String subject, UUID accountId);

    Optional<SosAlert> findAlertInAccount(UUID accountId, UUID alertId);

    Optional<SosAlert> attendAlert(UUID accountId, UUID alertId, UUID attendedByUserId,
                                   String note, Instant attendedAt);
}
