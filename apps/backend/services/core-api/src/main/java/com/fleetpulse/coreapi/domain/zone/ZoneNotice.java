package com.fleetpulse.coreapi.domain.zone;

import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Instant;
import java.time.LocalTime;
import org.jspecify.annotations.Nullable;

/** When a zone tells that a vehicle entered or left. Without hours it is at any time. */
public record ZoneNotice(When when, @Nullable Hours hours) {
    public enum When { ENTER, LEAVE, BOTH }

    public record Hours(LocalTime from, LocalTime until) {
        /** From 22:00 to 5:00 goes past midnight. */
        boolean contain(LocalTime time) {
            boolean started = !time.isBefore(from);
            boolean open = time.isBefore(until);
            return from.isBefore(until) ? started && open : started || open;
        }
    }

    public boolean wants(boolean entered, Instant at) {
        boolean side = when == When.BOTH || when == (entered ? When.ENTER : When.LEAVE);
        return side && (hours == null || hours.contain(at.atZone(VehicleStatsCalculator.ZONE).toLocalTime()));
    }
}
