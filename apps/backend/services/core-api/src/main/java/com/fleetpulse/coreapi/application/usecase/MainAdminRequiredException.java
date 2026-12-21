package com.fleetpulse.coreapi.application.usecase;

/** Raised when a non-main admin tries to perform a main-admin-only action such as plan or payment management. */
public class MainAdminRequiredException extends RuntimeException {
    public MainAdminRequiredException() {
        super("MAIN_ADMIN_REQUIRED");
    }
}
