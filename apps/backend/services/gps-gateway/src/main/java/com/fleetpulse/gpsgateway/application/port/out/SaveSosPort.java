package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.util.UUID;

public interface SaveSosPort {
    /** Saves the SOS once: a retry with the same {@code clientId} changes nothing. */
    void save(UUID vehicleId, PhoneSos sos);
}
