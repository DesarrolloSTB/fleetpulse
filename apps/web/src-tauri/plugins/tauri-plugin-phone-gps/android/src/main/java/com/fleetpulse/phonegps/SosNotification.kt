package com.fleetpulse.phonegps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri

/** The notification of an SOS: the count with "Cancel", and then the result with "Call 911" (FTW-287). */
internal object SosNotification {
    fun showCount(context: Context) = show(
        context,
        builder(context)
            .withButton(
                context, "Sending SOS", "Touch Cancel if it was a mistake", "Cancel",
                SosReceiver.button(context, SosReceiver.ACTION_CANCEL), SosCount.DELAY_MS,
            )
            .setOngoing(true),
    )

    fun showWaiting(context: Context) = show(
        context,
        result(context, "SOS not sent yet", "It goes out when the internet is back")
            .setOngoing(true)
            .setOnlyAlertOnce(true),
    )

    fun showSent(context: Context, place: String) = show(context, result(context, "SOS sent", place))

    /** It will never go out: the driver has to call. */
    fun showNotSent(context: Context, place: String) = show(context, result(context, "SOS not sent", place))

    fun clear(context: Context) = manager(context).cancel(ID)

    private fun result(context: Context, title: String, text: String): NotificationCompat.Builder {
        val dial = Intent(Intent.ACTION_DIAL, "tel:911".toUri())
        val call = PendingIntent.getActivity(context, 0, dial, PendingIntent.FLAG_IMMUTABLE)
        return builder(context).withButton(context, title, text, "Call 911", call)
    }

    private fun builder(context: Context): NotificationCompat.Builder {
        // It vibrates without a sound: nobody else in the cabin has to know it.
        val channel = NotificationChannel(CHANNEL_ID, "SOS", NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(null, null)
        channel.enableVibration(true)
        manager(context).createNotificationChannel(channel)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tracking)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    }

    private fun show(context: Context, notification: NotificationCompat.Builder) =
        manager(context).notify(ID, notification.build())

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private const val ID = 287
    private const val CHANNEL_ID = "phone-gps-sos"
}
