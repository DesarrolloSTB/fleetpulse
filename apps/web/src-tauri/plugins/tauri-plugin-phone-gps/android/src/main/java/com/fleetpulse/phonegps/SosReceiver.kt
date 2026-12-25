package com.fleetpulse.phonegps

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import java.time.Instant
import java.util.UUID

/** The "SOS" and "Cancel" buttons. They work on the locked phone, without opening the app (FTW-287). */
class SosReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SOS -> start(context.applicationContext)
            ACTION_CANCEL -> if (count.cancel()) SosNotification.clear(context)
        }
    }

    private fun start(context: Context) {
        TrackingState(context).load() ?: return
        if (!count.start { send(context) }) return
        // The count ends on time also with the screen off.
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fleetpulse:sos")
            .acquire(SosCount.DELAY_MS * 2)
        SosNotification.showCount(context)
    }

    private fun send(context: Context) {
        SosNotification.showWaiting(context)
        val sentAt = Instant.now().toString()
        TrackingQueue(context).addSos(sosBody(UUID.randomUUID().toString(), sentAt, TrackingUpdates.lastPoint), sentAt)
        LiveUpload.pace.standby = false // an SOS does not wait for the minute of a backup phone
        LiveUpload.start(context)
    }

    companion object {
        const val ACTION_SOS = "com.fleetpulse.phonegps.action.SOS"
        const val ACTION_CANCEL = "com.fleetpulse.phonegps.action.CANCEL_SOS"
        private val count = SosCount()

        fun button(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, SosReceiver::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
