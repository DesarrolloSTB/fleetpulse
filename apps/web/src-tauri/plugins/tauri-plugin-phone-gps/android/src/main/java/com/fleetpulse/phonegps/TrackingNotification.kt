package com.fleetpulse.phonegps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

object TrackingNotification {
    const val ID = 194

    fun build(context: Context, plate: String): Notification {
        createChannel(context)
        val stop = PendingIntent.getService(
            context,
            STOP_REQUEST,
            Intent(context, LocationTrackingService::class.java)
                .setAction(LocationTrackingService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tracking)
            .setContentTitle("Tracking $plate")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(context, OPEN_REQUEST, launch, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        return builder.build()
    }

    private fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tracking",
            NotificationManager.IMPORTANCE_LOW,
        )
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private const val CHANNEL_ID = "phone-gps-tracking"
    private const val STOP_REQUEST = 1
    private const val OPEN_REQUEST = 2
}
