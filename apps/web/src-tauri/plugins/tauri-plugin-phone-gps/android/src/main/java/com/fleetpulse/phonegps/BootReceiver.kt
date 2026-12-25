package com.fleetpulse.phonegps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Android does not let the service use the location after a restart until the driver opens the app (FTW-272). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        TrackingState(context).load()?.let { TrackingNotification.showInterrupted(context, it.plate) }
    }
}
