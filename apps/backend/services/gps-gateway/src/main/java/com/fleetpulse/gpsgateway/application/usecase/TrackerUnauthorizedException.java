package com.fleetpulse.gpsgateway.application.usecase;

public class TrackerUnauthorizedException extends RuntimeException {
    public TrackerUnauthorizedException() {
        super("Missing or invalid tracker token");
    }
}
