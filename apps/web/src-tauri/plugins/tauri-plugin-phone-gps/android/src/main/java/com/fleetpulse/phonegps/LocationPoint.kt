package com.fleetpulse.phonegps

import java.time.Instant

// Turns a location fix into the point sent to the server, without Android dependencies.
object LocationPoint {
    fun toPoint(
        lat: Double,
        lon: Double,
        timeMillis: Long,
        speedMps: Float?,
        bearing: Float?,
    ): Point {
        return Point(
            lat = lat,
            lon = lon,
            recordedAt = Instant.ofEpochMilli(timeMillis).toString(),
            speed = speedMps?.let { it * 3.6 },
            heading = bearing?.toDouble(),
        )
    }
}
