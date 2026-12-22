package com.fleetpulse.coreapi.application.usecase;

import java.util.Map;

/** Why a subscription request was rejected; the web adapter turns it into the HTTP answer. */
public class SubscriptionRejected extends RuntimeException {

    public enum Reason {
        NO_ACCOUNT, INVALID_VEHICLE_COUNT, PLAN_LIMIT_REACHED, REMOVE_USERS_FIRST,
        PAYMENT_IN_PROGRESS, NO_SUBSCRIPTION, CANCELED
    }

    private final Reason reason;
    private final Map<String, Object> details;

    public SubscriptionRejected(Reason reason) {
        this(reason, Map.of());
    }

    public SubscriptionRejected(Reason reason, Map<String, Object> details) {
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
