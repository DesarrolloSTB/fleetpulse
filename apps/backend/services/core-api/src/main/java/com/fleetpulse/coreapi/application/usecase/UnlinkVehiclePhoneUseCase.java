package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PhoneLinkPort;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public class UnlinkVehiclePhoneUseCase {
    private final PhoneLinkPort phones;

    public UnlinkVehiclePhoneUseCase(PhoneLinkPort phones) {
        this.phones = phones;
    }

    /** A phone that was replaced must not turn off the new one (FTW-344). False when the vehicle is not visible. */
    public boolean unlink(String subject, UUID vehicleId, @Nullable String deviceId) {
        return phones.unlink(subject, vehicleId, deviceId);
    }
}
