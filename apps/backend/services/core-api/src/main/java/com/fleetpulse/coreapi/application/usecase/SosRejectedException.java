package com.fleetpulse.coreapi.application.usecase;

/** Why an SOS or emergency-contact operation was rejected (FTW-186). */
public class SosRejectedException extends RuntimeException {

    public enum Reason {
        VEHICLE_NOT_FOUND,
        SOS_NOT_ALLOWED,
        POSITION_REQUIRED,
        INVALID_POSITION,
        ALERT_NOT_FOUND,
        ALREADY_ATTENDED,
        NOTE_REQUIRED,
        CONTACT_NOT_ALLOWED,
        CONTACT_NOT_FOUND
    }

    private final Reason reason;

    public SosRejectedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
