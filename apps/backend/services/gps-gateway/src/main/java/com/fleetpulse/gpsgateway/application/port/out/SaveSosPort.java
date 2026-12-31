package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.position.Position;
import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface SaveSosPort {
    /** Saves the SOS once: a retry with the same {@code clientId} changes nothing. */
    void save(UUID vehicleId, PhoneSos sos);

    /** A repeated packet, or another press in 5 minutes while the SOS is open, is the same SOS. */
    void savePanicButton(UUID vehicleId, Instant pressedAt, @Nullable Position position);
}
