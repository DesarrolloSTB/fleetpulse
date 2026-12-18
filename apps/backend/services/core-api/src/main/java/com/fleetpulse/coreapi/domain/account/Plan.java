package com.fleetpulse.coreapi.domain.account;

import java.math.BigDecimal;
import java.util.OptionalInt;

/** Plans with their limits and monthly per-vehicle prices (FTW-116, FTW-180, FTW-184). */
public enum Plan {
    PERSONAL(OptionalInt.of(3), 7, BigDecimal.valueOf(4), BigDecimal.valueOf(8)),
    FLEET(OptionalInt.of(25), 30, BigDecimal.valueOf(8), BigDecimal.valueOf(12)),
    BUSINESS(OptionalInt.of(100), 90, BigDecimal.valueOf(11), BigDecimal.valueOf(15));

    private final OptionalInt maxVehicles;
    private final int historyDays;
    private final BigDecimal phoneMonthlyPrice;
    private final BigDecimal gpsMonthlyPrice;

    Plan(OptionalInt maxVehicles, int historyDays, BigDecimal phoneMonthlyPrice, BigDecimal gpsMonthlyPrice) {
        this.maxVehicles = maxVehicles;
        this.historyDays = historyDays;
        this.phoneMonthlyPrice = phoneMonthlyPrice;
        this.gpsMonthlyPrice = gpsMonthlyPrice;
    }

    /** Vehicle limit for the plan. */
    public OptionalInt maxVehicles() {
        return maxVehicles;
    }

    public int historyDays() {
        return historyDays;
    }

    public BigDecimal phoneMonthlyPrice() {
        return phoneMonthlyPrice;
    }

    public BigDecimal gpsMonthlyPrice() {
        return gpsMonthlyPrice;
    }

    /** True when an account that already has {@code vehicleCount} vehicles may add one more. */
    public boolean allowsAnotherVehicle(int vehicleCount) {
        return maxVehicles.isEmpty() || vehicleCount < maxVehicles.getAsInt();
    }

    /** True when {@code totalVehicles} is at least 1 and within the plan's vehicle limit. */
    public boolean allowsVehicleCount(int totalVehicles) {
        return totalVehicles >= 1 && (maxVehicles.isEmpty() || totalVehicles <= maxVehicles.getAsInt());
    }

    /** Only Fleet and Business have drivers and vehicle owners; Personal has one user (US-04 #5). */
    public boolean allowsUserManagement() {
        return this != PERSONAL;
    }
}
