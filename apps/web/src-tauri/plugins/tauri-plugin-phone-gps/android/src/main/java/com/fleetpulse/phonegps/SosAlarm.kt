package com.fleetpulse.phonegps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat

/** The notification of an SOS for the admins and the owner of the vehicle (FTW-120). */
internal object SosAlarm {
    private var touchedVehicleId: String? = null

    /** The app opens, maybe because the person touched the notification. */
    fun onOpen(intent: Intent) {
        intent.getStringExtra(VEHICLE)?.let { touchedVehicleId = it }
    }

    /** Only once. */
    fun takeTouched(): String? = touchedVehicleId.also { touchedVehicleId = null }

    fun show(context: Context, sos: SosMessage) {
        createChannel(context)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.putExtra(VEHICLE, sos.vehicleId)
        val touch = open?.let {
            // The number makes one intent for each SOS: Android does not compare the extras.
            PendingIntent.getActivity(context, sos.alertId.hashCode(), it, PendingIntent.FLAG_IMMUTABLE)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tracking)
            .setContentTitle("SOS · ${sos.plate}")
            .setContentText("Touch to see the vehicle on the map")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(touch)
            .setAutoCancel(true)
            // The server can send the same SOS again.
            .setOnlyAlertOnce(true)
            .build()
        manager(context).notify(sos.alertId, ID, notification)
    }

    fun clear(context: Context, alertId: String) = manager(context).cancel(alertId, ID)

    fun clearAll(context: Context) =
        manager(context).activeNotifications.filter { it.id == ID }.forEach { clear(context, it.tag) }

    private fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "SOS of your vehicles", NotificationManager.IMPORTANCE_HIGH)
        channel.enableVibration(true)
        channel.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
        manager(context).createNotificationChannel(channel)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private const val VEHICLE = "com.fleetpulse.sos.VEHICLE"
    private const val ID = 120
    private const val CHANNEL_ID = "sos-of-vehicles"
}
