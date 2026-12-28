package com.fleetpulse.phonegps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat

/** Asks the driver if the phone travels in the truck, when its GPS does not answer (FTW-352). */
internal object AboardNotification {
    private var open = false

    /** The server repeats the question with each position, and the phone rings once. */
    @Synchronized
    fun update(context: Context, plate: String, asks: Boolean) {
        if (asks == open) return
        if (asks) show(context, plate) else hide(context)
        open = asks
    }

    @Synchronized
    fun clear(context: Context) {
        hide(context)
        open = false
    }

    fun hide(context: Context) = manager(context).cancel(ID)

    private fun show(context: Context, plate: String) {
        val channel = NotificationChannel(CHANNEL_ID, "Questions", NotificationManager.IMPORTANCE_HIGH)
        manager(context).createNotificationChannel(channel)
        val question = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tracking)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .withButton(
                context, "Are you in $plate?", "Its GPS does not answer", "Yes",
                AboardReceiver.button(context, AboardReceiver.ACTION_YES),
                second = "No" to AboardReceiver.button(context, AboardReceiver.ACTION_NO),
            )
        manager(context).notify(ID, question.build())
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private const val ID = 352
    private const val CHANNEL_ID = "phone-gps-question"
}
