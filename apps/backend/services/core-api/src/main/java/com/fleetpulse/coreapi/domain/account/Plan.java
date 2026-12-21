package com.fleetpulse.coreapi.domain.account;

import java.math.BigDecimal;
import java.util.OptionalInt;

/** Plans with their limits and monthly per-vehicle prices (FTW-116, FTW-180, FTW-184). */
public enum Plan {
    PERSONAL(OptionalInt.of(3), 7, BigDecimal.valueOf(4), BigDecimal.valueOf(8)),
    FLEET(OptionalInt.of(25), 30, BigDecimal.valueOf(8), BigDecimal.valueOf(12)),
    BUSINESS(OptionalInt.of(100), 90, BigDecimal.valueOf(11), BigDecimal.valueOf(15));

    /** Price of one GPS device, installed once (FTW-77; no rental). */
    public static final BigDecimal GPS_DEVICE_PRICE = BigDecimal.valueOf(89);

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

    /** Monthly price for the given paid phone and GPS vehicle counts (without IVA). */
    public BigDecimal monthlyPrice(int phoneVehicles, int gpsVehicles) {
        if (phoneVehicles < 0 || gpsVehicles < 0) {
            throw new IllegalArgumentException("Vehicle counts cannot be negative");
        }
        return phoneMonthlyPrice.multiply(BigDecimal.valueOf(phoneVehicles))
                .add(gpsMonthlyPrice.multiply(BigDecimal.valueOf(gpsVehicles)));
    }

    /** First month: monthly price plus the one-time GPS device for every paid GPS vehicle. */
    public BigDecimal firstMonthPrice(int phoneVehicles, int gpsVehicles) {
        return monthlyPrice(phoneVehicles, gpsVehicles)
                .add(GPS_DEVICE_PRICE.multiply(BigDecimal.valueOf(gpsVehicles)));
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
