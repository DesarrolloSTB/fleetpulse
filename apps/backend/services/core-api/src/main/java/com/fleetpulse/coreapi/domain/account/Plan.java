package com.fleetpulse.coreapi.domain.account;

import java.math.BigDecimal;
import java.util.OptionalInt;

/** Plans of Confluence 1.4 with their limits (FTW-116, FTW-180). Same codes as {@code account.plan}. */
public enum Plan {
    PERSONAL(OptionalInt.of(3), 7, BigDecimal.valueOf(8)),
    FLEET(OptionalInt.of(25), 30, BigDecimal.valueOf(12)),
    BUSINESS(OptionalInt.of(100), 90, BigDecimal.valueOf(18));

    private final OptionalInt maxVehicles;
    private final int historyDays;
    private final BigDecimal monthlyPrice;

    Plan(OptionalInt maxVehicles, int historyDays, BigDecimal monthlyPrice) {
        this.maxVehicles = maxVehicles;
        this.historyDays = historyDays;
        this.monthlyPrice = monthlyPrice;
    }

    /** Vehicle limit for the plan. */
    public OptionalInt maxVehicles() {
        return maxVehicles;
    }

    public int historyDays() {
        return historyDays;
    }

    public BigDecimal monthlyPrice() {
        return monthlyPrice;
    }

    /** True when an account that already has {@code vehicleCount} vehicles may add one more. */
    public boolean allowsAnotherVehicle(int vehicleCount) {
        return maxVehicles.isEmpty() || vehicleCount < maxVehicles.getAsInt();
    }

    /** Fleet and Business need a GT06 tracker as the main device; Personal may use any (US-03 #4). */
    public boolean acceptsMainDevice(String deviceType) {
        return this == PERSONAL || "GT06".equals(deviceType);
    }

    /** Only Fleet and Business have drivers and vehicle owners; Personal has one user (US-04 #5). */
    public boolean allowsUserManagement() {
        return this != PERSONAL;
    }
}
