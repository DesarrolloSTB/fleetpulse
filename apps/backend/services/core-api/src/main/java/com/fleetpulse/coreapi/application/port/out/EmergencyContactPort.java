package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.EmergencyContact;
import java.util.Optional;
import java.util.UUID;

/** Stores the emergency contact of a Personal account (FTW-186). */
public interface EmergencyContactPort {
    Optional<EmergencyContact> findByAccountId(UUID accountId);

    EmergencyContact save(UUID accountId, EmergencyContact contact);
}
