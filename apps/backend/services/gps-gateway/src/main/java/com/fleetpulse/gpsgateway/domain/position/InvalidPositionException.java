package com.fleetpulse.gpsgateway.domain.position;

/** Position data that breaks a rule of {@link Position}; the message is safe to show to the client. */
public class InvalidPositionException extends RuntimeException {
    public InvalidPositionException(String message) {
        super(message);
    }
}
