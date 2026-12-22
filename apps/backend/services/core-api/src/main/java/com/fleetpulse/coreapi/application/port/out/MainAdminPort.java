package com.fleetpulse.coreapi.application.port.out;

/** Checks whether a Keycloak user ({@code sub}) is the main admin of their account (FTW-201). */
public interface MainAdminPort {
    boolean isMainAdmin(String subject);
}
