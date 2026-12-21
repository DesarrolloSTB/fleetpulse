package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PhoneLinkPort;
import java.util.UUID;

public class UnlinkVehiclePhoneUseCase {
    private final PhoneLinkPort phones;

    public UnlinkVehiclePhoneUseCase(PhoneLinkPort phones) {
        this.phones = phones;
    }

    /** Revoke the phone link of a visible vehicle. False when the vehicle is not visible. */
    public boolean unlink(String subject, UUID vehicleId) {
        return phones.unlink(subject, vehicleId);
    }
}
