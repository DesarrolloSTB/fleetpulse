package com.fleetpulse.gpsgateway.domain.device;

import org.jspecify.annotations.Nullable;

/** How good a signal is, in the words that the web shows (FTW-304). */
public enum Signal {
    NONE, WEAK, GOOD;

    private static final int GOOD_SATELLITES = 7;
    private static final double GOOD_ACCURACY_METRES = 30;

    /** Level of a GT06 tracker, from 0 (no signal) to 4 (strong). Another value is not known. */
    public static @Nullable Signal ofMobile(int level) {
        return switch (level) {
            case 0 -> NONE;
            case 1, 2 -> WEAK;
            case 3, 4 -> GOOD;
            default -> null;
        };
    }

    /** A position already exists, so there is some signal. */
    public static Signal ofSatellites(int satellites) {
        return satellites < GOOD_SATELLITES ? WEAK : GOOD;
    }

    public static Signal ofAccuracy(double metres) {
        return metres > GOOD_ACCURACY_METRES ? WEAK : GOOD;
    }
}
