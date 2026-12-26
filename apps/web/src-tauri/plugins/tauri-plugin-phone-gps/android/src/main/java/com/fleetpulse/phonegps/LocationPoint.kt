package com.fleetpulse.phonegps

import java.time.Instant
import kotlin.math.roundToInt

// Turns a location fix into the point sent to the server, without Android dependencies.
object LocationPoint {
    // A fix from the mobile network can be hundreds of meters away from the phone.
    private const val MAX_ERROR_METERS = 100f

    fun isAccurate(errorMeters: Float?) = errorMeters != null && errorMeters <= MAX_ERROR_METERS

    fun toPoint(
        lat: Double,
        lon: Double,
        timeMillis: Long,
        speedMps: Float?,
        bearing: Float?,
        battery: Int?,
        errorMeters: Float? = null,
    ): Point {
        return Point(
            lat = lat,
            lon = lon,
            recordedAt = Instant.ofEpochMilli(timeMillis).toString(),
            speed = speedMps?.let { it * 3.6 },
            heading = bearing?.toDouble(),
            // Android answers a negative number when it does not know the level.
            battery = battery?.takeIf { it in 0..100 },
            accuracy = errorMeters?.roundToInt(),
        )
    }
}
