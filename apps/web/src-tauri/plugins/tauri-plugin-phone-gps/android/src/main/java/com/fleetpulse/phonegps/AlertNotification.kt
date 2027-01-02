package com.fleetpulse.phonegps

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/** The notification of an alert for the admins and the owners of the vehicle (FTW-120, FTW-354). */
internal object AlertNotification {
    private var touchedVehicleId: String? = null

    /** The app opens, maybe because the person touched the notification. */
    fun onOpen(intent: Intent) {
        intent.getStringExtra(VEHICLE)?.let { touchedVehicleId = it }
    }

    /** Only once. */
    fun takeTouched(): String? = touchedVehicleId.also { touchedVehicleId = null }

    fun show(context: Context, alert: AlertMessage) {
        alert.channel.create(manager(context))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.putExtra(VEHICLE, alert.vehicleId)
        val touch = open?.let {
            // The number makes one intent for each alert: Android does not compare the extras.
            PendingIntent.getActivity(context, alert.alertId.hashCode(), it, PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, alert.channel.id)
            .setSmallIcon(R.drawable.ic_tracking)
            .setContentTitle(alert.kind.title(alert.plate))
            .setContentText("Touch to see it on the map")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(touch)
            .setAutoCancel(true)
            // Alone: a touch on a group that Android makes opens the app without a vehicle and removes all of them.
            .setGroup(alert.alertId)
            // The server can send the same alert again.
            .setOnlyAlertOnce(true)
            .build()
        manager(context).notify(alert.alertId, ID, notification)
    }

    fun clear(context: Context, alertId: String) = manager(context).cancel(alertId, ID)

    fun clearAll(context: Context) =
        manager(context).activeNotifications.filter { it.id == ID }.forEach { clear(context, it.tag) }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private const val VEHICLE = "com.fleetpulse.sos.VEHICLE"
    private const val ID = 120
}
