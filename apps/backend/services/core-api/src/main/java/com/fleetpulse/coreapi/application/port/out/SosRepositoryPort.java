package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.SavedSos;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.domain.sos.VehicleSosContext;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Persistence port for SOS alerts and events (FTW-186). */
public interface SosRepositoryPort {

    Optional<VehicleSosContext> findVehicleContext(String subject, UUID vehicleId);

    Optional<SavedSos> findByClientId(UUID vehicleId, UUID clientId);

    SavedSos saveSos(UUID accountId, UUID vehicleId, @Nullable UUID clientId,
                     @Nullable Double lat, @Nullable Double lon, @Nullable Instant positionAt, Instant sentAt, Instant receivedAt);

    void markPublished(UUID alertId, Instant publishedAt);

    List<SosAlert> findUndeliveredOpenAppSos(int limit);

    int escalateUnattended(int limit);

    void markContactNotified(UUID alertId, Instant notifiedAt);

    Optional<UUID> findAdminUserId(String subject, UUID accountId);

    Optional<SosAlert> findAlertInAccount(UUID accountId, UUID alertId);

    Optional<SosAlert> attendAlert(UUID accountId, UUID alertId, UUID attendedByUserId,
                                   String note, Instant attendedAt);
}
