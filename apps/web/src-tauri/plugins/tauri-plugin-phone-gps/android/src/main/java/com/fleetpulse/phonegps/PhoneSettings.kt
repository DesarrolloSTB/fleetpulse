package com.fleetpulse.phonegps

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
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

    /** Opens the list of apps that the maker lets work in the background, or the page of this app if there is none. */
    fun openAutostart() {
        val opened = makerScreens(Build.MANUFACTURER).any { runCatching { activity.startActivity(intentOf(it)) }.isSuccess }
        if (!opened) activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
    }

    private fun intentOf(screen: MakerScreen): Intent =
        if (screen.activity != null) Intent().setClassName(screen.app, screen.activity)
        // For Samsung, 2 is the list of the apps that never sleep. The other makers do not read it.
        else Intent(screen.action).setPackage(screen.app).putExtra("activity_type", 2)
}
