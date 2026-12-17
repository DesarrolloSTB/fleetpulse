package com.fleetpulse.coreapi.domain.account;

import java.util.OptionalInt;

/** Plans of Confluence 1.4 with their limits (FTW-116). Same codes as {@code account.plan}. */
public enum Plan {
    PERSONAL(OptionalInt.of(3), 7),
    FLEET(OptionalInt.of(50), 30),
    BUSINESS(OptionalInt.empty(), 90);

    private final OptionalInt maxVehicles;
    private final int historyDays;

    Plan(OptionalInt maxVehicles, int historyDays) {
        this.maxVehicles = maxVehicles;
        this.historyDays = historyDays;
    }

    /** Empty when the plan has no vehicle limit (Business). */
    public OptionalInt maxVehicles() {
        return maxVehicles;
    }

    public int historyDays() {
        return historyDays;
    }

    /** True when an account that already has {@code vehicleCount} vehicles may add one more. */
    public boolean allowsAnotherVehicle(int vehicleCount) {
        return maxVehicles.isEmpty() || vehicleCount < maxVehicles.getAsInt();
    }

    /** Fleet and Business need a Coban as the main device; Personal may use any (US-03 #4). */
    public boolean acceptsMainDevice(String deviceType) {
        return this == PERSONAL || "COBAN".equals(deviceType);
    }

    /** Only Fleet and Business have drivers and vehicle owners; Personal has one user (US-04 #5). */
    public boolean allowsUserManagement() {
        return this != PERSONAL;
    }
}
