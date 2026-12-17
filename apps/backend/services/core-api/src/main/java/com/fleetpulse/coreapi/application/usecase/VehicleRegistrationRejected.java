package com.fleetpulse.coreapi.application.usecase;

import java.util.Map;

/** Why a vehicle was not registered; the web adapter turns the reason into the HTTP answer. */
public class VehicleRegistrationRejected extends RuntimeException {

    public enum Reason { NO_ACCOUNT, DEVICE_NOT_ALLOWED, UNKNOWN_USER, PLAN_LIMIT_REACHED, PLATE_TAKEN, IMEI_TAKEN }

    private final Reason reason;
    private final Map<String, Object> details;

    public VehicleRegistrationRejected(Reason reason) {
        this(reason, Map.of());
    }

    public VehicleRegistrationRejected(Reason reason, Map<String, Object> details) {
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
