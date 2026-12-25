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
        manager(context).cancel(NOTICE_ID)
        val stop = PendingIntent.getService(
            context,
            STOP_REQUEST,
            Intent(context, LocationTrackingService::class.java)
                .setAction(LocationTrackingService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return builder(context)
            .withButton(
                context, "Tracking $plate", null, "SOS", SosReceiver.button(context, SosReceiver.ACTION_SOS),
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    fun showEnded(context: Context, plate: String) =
        notice(context, "Tracking of $plate ended", "This phone is not linked to the vehicle any more.")

    /** The phone restarted, or Android ended the app. The driver may have opened it again already. */
    fun showInterrupted(context: Context, plate: String) {
        if (LocationTrackingService.running) return
        notice(context, "Tracking of $plate stopped", "The phone restarted or closed the app. Open the app to continue.")
    }

    private fun notice(context: Context, title: String, text: String) {
        val notice = builder(context).setContentTitle(title).setContentText(text).setAutoCancel(true).build()
        manager(context).notify(NOTICE_ID, notice)
    }

    private fun builder(context: Context): NotificationCompat.Builder {
        createChannel(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tracking)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(context, OPEN_REQUEST, launch, PendingIntent.FLAG_IMMUTABLE),
            )
        }
        return builder
    }

    private fun createChannel(context: Context) {
        // Not a "silent" channel: a phone can hide those on the lock screen, and the SOS button is here (FTW-287).
        val channel = NotificationChannel(CHANNEL_ID, "Tracking", NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(null, null)
        manager(context).createNotificationChannel(channel)
        // Android does not let an app raise the importance of a channel that exists.
        manager(context).deleteNotificationChannel("phone-gps-tracking")
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private const val NOTICE_ID = 195
    private const val CHANNEL_ID = "phone-gps"
    private const val STOP_REQUEST = 1
    private const val OPEN_REQUEST = 2
}
