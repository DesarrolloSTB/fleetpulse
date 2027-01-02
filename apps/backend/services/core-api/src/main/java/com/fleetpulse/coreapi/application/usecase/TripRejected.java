package com.fleetpulse.coreapi.application.usecase;

/** Why a customer, route, trip or zone operation was refused; the web advice maps the reason to HTTP. */
public class TripRejected extends RuntimeException {
    public enum Reason {
        INVALID_PLACE, INVALID_ROUTE,
        NO_ACCOUNT, ROLE_NOT_ALLOWED, PLAN_NOT_ALLOWED, ACCOUNT_READ_ONLY,
        CUSTOMER_NOT_FOUND, CUSTOMER_NAME_TAKEN, CUSTOMER_HAS_TRIPS,
        VEHICLE_NOT_FOUND, ROUTE_NOT_FOUND, ROUTE_IN_USE,
        TRIP_NOT_FOUND, INVALID_TRIP_STATUS, VEHICLE_HAS_ACTIVE_TRIP, SHARE_LINKS_NOT_ALLOWED,
        CUSTOMER_WITHOUT_EMAIL, EMAIL_JUST_SENT,
        ZONE_NOT_FOUND, ZONE_NAME_TAKEN
    }

    private final Reason reason;

    public TripRejected(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
