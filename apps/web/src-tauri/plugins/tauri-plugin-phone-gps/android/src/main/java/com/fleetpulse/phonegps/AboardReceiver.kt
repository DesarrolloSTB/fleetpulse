package com.fleetpulse.phonegps

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant

/** The "Yes" and "No" buttons. They work on the locked phone, without opening the app (FTW-352). */
class AboardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AboardNotification.hide(context)
        TrackingUpdates.executor.execute {
            TrackingQueue(context).addAboard(intent.action == ACTION_YES, Instant.now().toString())
            LiveUpload.start(context)
        }
    }

    companion object {
        const val ACTION_YES = "com.fleetpulse.phonegps.action.ABOARD_YES"
        const val ACTION_NO = "com.fleetpulse.phonegps.action.ABOARD_NO"

        fun button(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AboardReceiver::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
