package com.fleetpulse.coreapi.application.usecase;

/** Why a user operation was refused; the web adapter turns the reason into the HTTP answer. */
public class UserManagementRejected extends RuntimeException {

    public enum Reason {
        NO_ACCOUNT, PLAN_NOT_ALLOWED, ENGINE_PERMISSION_NOT_ALLOWED, PHONE_REQUIRED,
        ONE_VEHICLE_PER_DRIVER, UNKNOWN_VEHICLE, EMAIL_TAKEN, USER_NOT_FOUND,
        ROLE_NOT_ALLOWED, USER_IN_USE, MAIN_ADMIN_PROTECTED
    }

    private final Reason reason;

    public UserManagementRejected(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
