package com.fleetpulse.phonegps

import android.Manifest.permission
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.ResultReceiver
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import app.tauri.plugin.JSObject
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal class TrackingControl(private val context: Context) {
    private val store = LinkStore(context)
    private val state = TrackingState(context)

    fun status(): JSObject {
        // A forced stop or a restart of the phone ends the service but not the saved session.
        val collecting = state.load() != null &&
            runCatching { send(LocationTrackingService.ACTION_START) }.getOrDefault(false)
        val link = store.load()
        return JSObject().apply {
            put("state", if (collecting) "collecting" else "idle")
            put("linked", link != null)
            put("plate", link?.plate ?: JSONObject.NULL)
            val power = context.getSystemService(PowerManager::class.java)
            put("needsBattery", !power.isIgnoringBatteryOptimizations(context.packageName))
            // The maker has its own list of apps that work in the background.
            put("needsAutostart", makerScreens(Build.MANUFACTURER).isNotEmpty())
        }
    }

    fun start() {
        val link = checkNotNull(store.load()) { "NOT_LINKED: Link this phone to a vehicle first" }
        val granted = PackageManager.PERMISSION_GRANTED
        check(ContextCompat.checkSelfPermission(context, permission.ACCESS_FINE_LOCATION) == granted &&
            ContextCompat.checkSelfPermission(context, permission.ACCESS_COARSE_LOCATION) == granted) {
            "LOCATION_PERMISSION: Allow precise location access"
        }
        val manager = context.getSystemService(LocationManager::class.java)
        check(manager != null && LocationManagerCompat.isLocationEnabled(manager)) { "LOCATION_OFF: Turn on location services" }
        check(NotificationManagerCompat.from(context).areNotificationsEnabled()) {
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
        val intent = Intent(context, LocationTrackingService::class.java)
            .setAction(action)
            .putExtra(LocationTrackingService.EXTRA_REPLY, reply)
        ContextCompat.getMainExecutor(context).execute {
            try {
                if (plate != null) {
                    intent.putExtra(LocationTrackingService.EXTRA_PLATE, plate)
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            } catch (error: Exception) {
                result.completeExceptionally(error)
            }
        }
        return result.get(10, TimeUnit.SECONDS)
    }
}
