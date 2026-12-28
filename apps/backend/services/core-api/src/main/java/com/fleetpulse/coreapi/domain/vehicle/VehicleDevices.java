package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** The GPS of a vehicle and the phone that is its backup (FTW-353). Null for a GPS that never reported and a phone
 * that is off. */
public record VehicleDevices(
        @Nullable DeviceReport gps,
        @Nullable DeviceReport phone,
        boolean phoneWithVehicle,
        boolean phoneGivesLocation) {

    /** The same limits as gps-gateway (FTW-352): with the engine off, a GPS rests. */
    private static final Duration GPS_PARKED = Duration.ofMinutes(40);
    private static final Duration GPS_MOVING = Duration.ofMinutes(2);
    /** A phone sends at least each minute, but Android can hold it for a while. */
    private static final Duration PHONE = Duration.ofMinutes(5);
    /** A phone that was unlinked or replaced never says that it stops. */
    private static final Duration PHONE_FORGOTTEN = Duration.ofDays(1);

    /** With the engine on only a location counts: a GPS without satellites is of no use. */
    public static VehicleDevices of(@Nullable Instant gpsAt, @Nullable Instant fixAt, boolean engineOff,
            @Nullable Instant phoneAt, boolean phoneWithVehicle, @Nullable Instant coverUntil, Instant now) {
        Instant gpsSign = engineOff || fixAt == null ? gpsAt : fixAt;
        boolean phoneOff = phoneAt == null || phoneAt.isBefore(now.minus(PHONE_FORGOTTEN));
        return new VehicleDevices(
                gpsSign == null ? null : DeviceReport.of(gpsSign, engineOff ? GPS_PARKED : GPS_MOVING, now),
                phoneOff ? null : DeviceReport.of(phoneAt, PHONE, now),
                phoneWithVehicle,
                coverUntil != null && (fixAt == null || coverUntil.isAfter(fixAt)));
    }
}
