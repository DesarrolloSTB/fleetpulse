package com.fleetpulse.coreapi.application.usecase;

import java.util.Map;

/** Why a sign-up request was rejected (FTW-184). */
public class SignupRejected extends RuntimeException {

    public enum Reason { EMAIL_TAKEN, CONTACT_REQUIRED, INVALID_VEHICLE_COUNT }

    private final Reason reason;
    private final Map<String, Object> details;

    public SignupRejected(Reason reason) {
        this(reason, Map.of());
    }

    public SignupRejected(Reason reason, Map<String, Object> details) {
        super(reason.name());
        this.reason = reason;
        this.details = details;
    }

    public Reason reason() {
        return reason;
    }

    public Map<String, Object> details() {
        return details;
    }
}
