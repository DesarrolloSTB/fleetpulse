package com.fleetpulse.phonegps

// While the GPS of the vehicle works, the phone sends its points once per minute and not with each one (FTW-289).
internal class UploadPace {
    @Volatile
    var standby = false
    private var lastStart: Long? = null

    fun isTime(nowMs: Long): Boolean {
        val last = lastStart
        if (standby && last != null && nowMs - last < STANDBY_MS) return false
        lastStart = nowMs
        return true
    }

    private companion object {
        const val STANDBY_MS = 60_000L
    }
}
