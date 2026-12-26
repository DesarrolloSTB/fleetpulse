package com.fleetpulse.phonegps

import android.content.Context
import android.location.Location
import android.os.BatteryManager
import android.os.SystemClock
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Task
import java.util.concurrent.Executors

internal class TrackingUpdates(
    private val context: Context,
    val session: String,
    private val queue: TrackingQueue,
) : LocationCallback() {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    private var pace = LocationPace(SystemClock.elapsedRealtime())
    private var interval = LocationPace.FAST_MS

    /** Where it moved for the last time. */
    private var place: Location? = null

    @Volatile
    private var active = true

    fun start(onFailure: () -> Unit) {
        lastPoint = null
        current = this
        request().addOnFailureListener { if (active) onFailure() }
    }

    @Synchronized
    fun cancel() {
        active = false
        client.removeLocationUpdates(this)
    }

    /** The same callback replaces the earlier request. */
    private fun request(): Task<Void> {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval)
        // Android also gives the positions that other apps ask for. In the slow pace they are not needed.
        if (interval == LocationPace.SLOW_MS) request.setMinUpdateIntervalMillis(interval)
        return client.requestLocationUpdates(request.build(), executor, this)
    }

    @Synchronized
    private fun change(next: Long) {
        if (!active || next == interval) return
        interval = next
        // The next position asks for the change again.
        request().addOnFailureListener(executor) { interval = 0 }
    }

    private fun hurry() {
        pace = LocationPace(SystemClock.elapsedRealtime())
        change(LocationPace.FAST_MS)
    }

    override fun onLocationResult(result: LocationResult) {
        val battery = context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val now = SystemClock.elapsedRealtime()
        for (location in result.locations) {
            if (!active) return
            val errorMeters = location.accuracy.takeIf { location.hasAccuracy() }
            if (!LocationPoint.isAccurate(errorMeters)) continue
            val speed = location.speed.takeIf { location.hasSpeed() }
            val point = LocationPoint.toPoint(
                lat = location.latitude,
                lon = location.longitude,
                timeMillis = location.time,
                speedMps = speed,
                bearing = location.bearing.takeIf { location.hasBearing() },
                battery = battery,
                errorMeters = errorMeters,
            )
            lastPoint = point
            queue.addPoint(session, point)
            val meters = (place ?: location).distanceTo(location) - location.accuracy
            if (pace.moves(now, speed, meters) || place == null) place = location
        }
        change(pace.next(now))
        LiveUpload.start(context)
    }

    companion object {
        // Keep writes ordered across service restarts in this process.
        val executor = Executors.newSingleThreadExecutor()

        @Volatile
        private var current: TrackingUpdates? = null

        /** An SOS does not use a position of one minute ago. */
        fun hurry() = executor.execute { current?.hurry() }

        /** The position of an SOS (FTW-287). */
        @Volatile
        var lastPoint: Point? = null
            private set
    }
}
