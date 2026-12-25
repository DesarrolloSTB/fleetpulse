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
        manager(context).cancel(ENDED_ID)
        val stop = PendingIntent.getService(
            context,
            STOP_REQUEST,
            Intent(context, LocationTrackingService::class.java)
                .setAction(LocationTrackingService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return builder(context, "Tracking $plate")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    fun showEnded(context: Context, plate: String) {
        val ended = builder(context, "Tracking of $plate ended")
            .setContentText("This phone is not linked to the vehicle any more.")
            .setAutoCancel(true)
            .build()
        manager(context).notify(ENDED_ID, ended)
    }

    private fun builder(context: Context, title: String): NotificationCompat.Builder {
        createChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tracking)
            .setContentTitle(title)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(context, OPEN_REQUEST, launch, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        return builder
    }

    private fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tracking",
            NotificationManager.IMPORTANCE_LOW,
        )
        manager(context).createNotificationChannel(channel)
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private const val ENDED_ID = 195
    private const val CHANNEL_ID = "phone-gps-tracking"
    private const val STOP_REQUEST = 1
    private const val OPEN_REQUEST = 2
}
