package com.fleetpulse.phonegps

// The phone sends every position while the vehicle moves, and fewer when it does not move (FTW-296).
internal class LocationPace(private var movedAt: Long) {
    /** With one position per minute the speed is often missing, so the [meters] from the last place also count. */
    fun moves(nowMs: Long, speedMps: Float?, meters: Float): Boolean {
        val moves = meters > STILL_METERS || (speedMps ?: 0f) > STILL_MPS
        if (moves) movedAt = nowMs
        return moves
    }

    /** Milliseconds until the next position. */
    fun next(nowMs: Long): Long = if (nowMs - movedAt >= STILL_AFTER_MS) SLOW_MS else FAST_MS

    companion object {
        const val FAST_MS = 5_000L
        const val SLOW_MS = 60_000L
        private const val STILL_AFTER_MS = 180_000L
        private const val STILL_METERS = 100f
        /** The server uses the same limit in VehicleStatus: 5.4 km/h. */
        private const val STILL_MPS = 1.5f
    }
}
