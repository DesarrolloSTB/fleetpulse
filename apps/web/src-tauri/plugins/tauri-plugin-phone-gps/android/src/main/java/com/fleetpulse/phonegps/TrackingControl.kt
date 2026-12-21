package com.fleetpulse.phonegps

import android.Manifest.permission
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.os.ResultReceiver
import android.view.View
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import app.tauri.plugin.JSObject
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal class TrackingControl(private val activity: Activity) {
    private val store = LinkStore(activity)
    private val state = TrackingState(activity)

    fun status(): JSObject {
        val link = store.load()
        return JSObject().apply {
            put("state", if (state.load() == null) "idle" else "collecting")
            put("linked", link != null)
            put("plate", link?.plate ?: JSONObject.NULL)
        }
    }

    fun start() {
        val link = checkNotNull(store.load()) { "NOT_LINKED: Link this phone to a vehicle first" }
        val granted = PackageManager.PERMISSION_GRANTED
        check(ContextCompat.checkSelfPermission(activity, permission.ACCESS_FINE_LOCATION) == granted &&
            ContextCompat.checkSelfPermission(activity, permission.ACCESS_COARSE_LOCATION) == granted) {
            "LOCATION_PERMISSION: Allow precise location access"
        }
        val manager = activity.getSystemService(LocationManager::class.java)
        check(manager != null && LocationManagerCompat.isLocationEnabled(manager)) { "LOCATION_OFF: Turn on location services" }
        check(NotificationManagerCompat.from(activity).areNotificationsEnabled()) {
            "NOTIFICATIONS_BLOCKED: Allow notifications for this app"
        }
        check(send(LocationTrackingService.ACTION_START, link.plate)) { "Tracking could not start" }
    }

    fun stop() {
        send(LocationTrackingService.ACTION_STOP)
    }

    private fun send(action: String, plate: String? = null): Boolean {
        val result = CompletableFuture<Boolean>()
        val reply = object : ResultReceiver(null) {
            override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                result.complete(resultCode == 1)
            }
        }
        val intent = Intent(activity, LocationTrackingService::class.java)
            .setAction(action)
            .putExtra(LocationTrackingService.EXTRA_REPLY, reply)
        activity.runOnUiThread {
            try {
                if (plate != null) {
                    check(activity.window.decorView.windowVisibility == View.VISIBLE && !activity.isFinishing &&
                        !activity.isDestroyed) { "Open the app to start tracking" }
                    intent.putExtra(LocationTrackingService.EXTRA_PLATE, plate)
                    ContextCompat.startForegroundService(activity, intent)
                } else {
                    activity.startService(intent)
                }
            } catch (error: Exception) {
                result.completeExceptionally(error)
            }
        }
        return result.get(10, TimeUnit.SECONDS)
    }
}
