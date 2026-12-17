package com.fleetpulse.coreapi.application.port.out;

import java.util.Optional;
import java.util.UUID;

public interface PhoneLinkPort {
    /** Atomically replace the device of a visible vehicle and return its new tracker ID. */
    Optional<String> link(String subject, UUID vehicleId, byte[] tokenDigest);
}
