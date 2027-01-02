package com.fleetpulse.phonegps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager

/** In the settings of the phone the person can change the sound of each one, or turn it off. */
internal enum class AlertChannel(val id: String, private val label: String, private val alarm: Boolean) {
    SOS("sos-of-vehicles", "SOS of your vehicles", alarm = true),
    WATCHED("watched-vehicles", "Vehicles on watch", alarm = true),
    UNPLUGGED("unplugged-gps", "GPS unplugged", alarm = false);

    fun create(manager: NotificationManager) {
        val channel = NotificationChannel(id, label, NotificationManager.IMPORTANCE_HIGH)
        channel.enableVibration(true)
        if (alarm) {
            channel.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
        manager.createNotificationChannel(channel)
    }
}
