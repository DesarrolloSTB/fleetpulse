package com.fleetpulse.phonegps

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/** The settings of Android that let the app send in the background. */
internal class PhoneSettings(private val activity: Activity) {
    private val app = Uri.parse("package:${activity.packageName}")

    /** With battery optimization, Android delays the points of a phone with the screen off. */
    fun askForBattery() {
        val power = activity.getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(activity.packageName)) return
        val question = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)
        // Xiaomi has three screens for this action: the one of Android is a simple yes or no.
        runCatching { activity.startActivity(Intent(question).setPackage("com.android.settings")) }
            // A phone without this screen keeps tracking, with the delays of Android.
            .onFailure { runCatching { activity.startActivity(question) } }
    }

    /** This screen is not in the Android documentation: another version of the phone may not have it. */
    fun openAutostart() {
        runCatching { activity.startActivity(Intent("miui.intent.action.OP_AUTO_START")) }
            .onFailure { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) }
    }
}
