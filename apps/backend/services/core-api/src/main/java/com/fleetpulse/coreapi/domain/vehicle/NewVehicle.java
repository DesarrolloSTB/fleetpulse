package com.fleetpulse.coreapi.domain.vehicle;

import java.util.UUID;

/** A vehicle and its GPS device as the account admin registers them (FTW-116, US-03). */
public record NewVehicle(String plate, String model, UUID driverId, UUID ownerId,
                         String imei, String deviceType, String ownership) {

    /** The customer's own device is already in the car; a bought or rented one waits for the installer. */
    public String installationStatus() {
        return "CUSTOMER".equals(ownership) ? "INSTALLED" : "PENDING";
    }
}
