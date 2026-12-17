package com.fleetpulse.coreapi.domain.account;

import org.jspecify.annotations.Nullable;

/** Command to register a new pending-payment account and its admin user (FTW-184). */
public record SignupCommand(
        String accountName,
        Plan plan,
        String adminName,
        String email,
        String password,
        int gpsVehicles,
        int phoneVehicles,
        @Nullable String contactPhone,
        @Nullable String city) {

    @Override
    public String toString() {
        return "SignupCommand[accountName=%s, plan=%s, adminName=%s, email=%s, gpsVehicles=%d, phoneVehicles=%d]"
                .formatted(accountName, plan, adminName, email, gpsVehicles, phoneVehicles);
    }
}
