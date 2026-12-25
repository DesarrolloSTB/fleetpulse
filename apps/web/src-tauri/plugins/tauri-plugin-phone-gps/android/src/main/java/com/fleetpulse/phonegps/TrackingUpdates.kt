package com.fleetpulse.phonegps

import android.content.Context
import android.os.BatteryManager
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.concurrent.Executors

internal class TrackingUpdates(
    private val context: Context,
    val session: String,
    private val queue: TrackingQueue,
) : LocationCallback() {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    @Volatile
    private var active = true

    fun start(onFailure: () -> Unit) {
        lastPoint = null
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L).build()
        client.requestLocationUpdates(request, executor, this)
            .addOnFailureListener { if (active) onFailure() }
    }

    fun cancel() {
        active = false
        client.removeLocationUpdates(this)
    }

    override fun onLocationResult(result: LocationResult) {
        val battery = context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        for (location in result.locations) {
            if (!active) return
            if (!LocationPoint.isAccurate(location.accuracy.takeIf { location.hasAccuracy() })) continue
            val point = LocationPoint.toPoint(
                lat = location.latitude,
                lon = location.longitude,
                timeMillis = location.time,
                speedMps = location.speed.takeIf { location.hasSpeed() },
                bearing = location.bearing.takeIf { location.hasBearing() },
                battery = battery,
            )
            lastPoint = point
            queue.addPoint(session, point)
        }
        LiveUpload.start(context)
    }

    companion object {
        // Keep writes ordered across service restarts in this process.
        val executor = Executors.newSingleThreadExecutor()

        /** The position of an SOS (FTW-287). */
        @Volatile
        var lastPoint: Point? = null
            private set
    }
}
