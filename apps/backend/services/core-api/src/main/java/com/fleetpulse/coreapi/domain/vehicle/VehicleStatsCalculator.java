package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Computes per-day vehicle statistics from a time-ordered stream of {@link HistoryPoint}s
 * and per-day alert counts in constant memory per day.
 */
public final class VehicleStatsCalculator {
    public static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    public static final double MOVING_SPEED_THRESHOLD_KMH = 5.0;
    public static final Duration MAX_MOVING_GAP = Duration.ofMinutes(5);
    /** A still GPS gives a slightly different position each time: a shorter step is not distance (FTW-276). */
    private static final double MIN_STEP_KM = 0.02;
    private static final double EARTH_RADIUS_KM = 6371.0088;

    private final Map<LocalDate, DayAccumulator> days = new TreeMap<>();
    private @Nullable HistoryPoint previous;
    /** The last point that added distance, so the small steps of a slow vehicle add up. */
    private @Nullable HistoryPoint counted;
    private @Nullable LocalDate previousDay;

    public void accept(HistoryPoint point) {
        LocalDate day = point.recordedAt().atZone(ZONE).toLocalDate();
        DayAccumulator acc = days.computeIfAbsent(day, ignored -> new DayAccumulator());
        acc.hasPositions = true;
        acc.knowsEngine |= point.ignition() != null;
        if (point.speed() != null) {
            acc.recordSpeed(point.speed().doubleValue());
        }
        if (previous != null && day.equals(previousDay)) {
            double stepKm = haversineKm(
                    counted.lat().doubleValue(), counted.lon().doubleValue(),
                    point.lat().doubleValue(), point.lon().doubleValue());
            if (stepKm >= MIN_STEP_KM) {
                acc.distanceKm += stepKm;
                counted = point;
            }
            Duration gap = Duration.between(previous.recordedAt(), point.recordedAt());
            boolean known = previous.speed() != null && !gap.isNegative() && gap.compareTo(MAX_MOVING_GAP) <= 0;
            if (known && previous.speed().doubleValue() > MOVING_SPEED_THRESHOLD_KMH) {
                acc.movingMillis += gap.toMillis();
                if (acc.firstStartAt == null) {
                    acc.firstStartAt = previous.recordedAt();
                }
                acc.lastStopAt = point.recordedAt();
            } else if (known && Boolean.TRUE.equals(previous.ignition())) {
                acc.idleMillis += gap.toMillis();
            }
        } else {
            counted = point;
        }
        previous = point;
        previousDay = day;
    }

    public void addAlerts(LocalDate day, int count) {
        if (count > 0) {
            days.computeIfAbsent(day, ignored -> new DayAccumulator()).alertCount += count;
        }
    }

    public List<VehicleDailyStats> result() {
        return days.entrySet().stream()
                .map(e -> new VehicleDailyStats(
                        e.getKey(),
                        e.getValue().distanceKm,
                        e.getValue().movingMillis / 60_000.0,
                        e.getValue().knowsEngine ? e.getValue().idleMillis / 60_000.0 : null,
                        e.getValue().maxSpeedKmh,
                        e.getValue().alertCount,
                        e.getValue().hasPositions,
                        e.getValue().firstStartAt,
                        e.getValue().lastStopAt))
                .toList();
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static final class DayAccumulator {
        double distanceKm;
        long movingMillis;
        /** Engine on without moving. Not known with a phone: it does not report the engine (FTW-379). */
        long idleMillis;
        boolean knowsEngine;
        double maxSpeedKmh;
        int alertCount;
        boolean hasPositions;
        @Nullable Instant firstStartAt;
        @Nullable Instant lastStopAt;

        void recordSpeed(double speed) {
            if (speed > maxSpeedKmh) {
                maxSpeedKmh = speed;
            }
        }
    }
}
