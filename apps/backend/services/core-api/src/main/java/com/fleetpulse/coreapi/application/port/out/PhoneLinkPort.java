package com.fleetpulse.coreapi.application.port.out;

import java.util.Optional;
import java.util.UUID;

public interface PhoneLinkPort {
    /** Atomically replace the device of a visible vehicle and return its new tracker ID. */
    Optional<String> link(String subject, UUID vehicleId, byte[] tokenDigest);

    /** Revoke the phone link of a visible vehicle without touching its device. False when not visible. */
    boolean unlink(String subject, UUID vehicleId);
}
