package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.PhoneLink;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface PhoneLinkPort {
    /** Atomically replace the device of a visible vehicle and return its new tracker ID. */
    Optional<String> link(String subject, UUID vehicleId, byte[] tokenDigest);

    /** The phone of a visible vehicle. Empty when the user does not see the vehicle. */
    Optional<PhoneLink> find(String subject, UUID vehicleId);

    /** Revoke this phone, or the one that the user linked when an old app does not say which. False when not visible. */
    boolean unlink(String subject, UUID vehicleId, @Nullable String deviceId);
}
