package com.fleetpulse.gpsgateway.application.usecase;

public class UnknownImeiException extends RuntimeException {
    public UnknownImeiException(String imei) {
        super("Unknown IMEI: " + imei);
    }
}
