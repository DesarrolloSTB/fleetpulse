package com.fleetpulse.phonegps

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Android fades out the F of its splash before it shows the app, and it blinks. Here the F of the window takes its place at once
 * (FTW-301). It also knows if the app is on the screen and if an SOS opened it: the plugin is loaded too late for that (FTW-120).
 */
class FleetApp : Application(), Application.ActivityLifecycleCallbacks {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) {
        if (Build.VERSION.SDK_INT >= 31) activity.splashScreen.setOnExitAnimationListener { it.remove() }
        // With a state, Android repeats the intent of the first time.
        if (state == null) AlertNotification.onOpen(activity.intent)
        (activity as? ComponentActivity)?.addOnNewIntentListener(AlertNotification::onOpen)
    }

    override fun onActivityResumed(activity: Activity) {
        onScreen = true
    }

    override fun onActivityPaused(activity: Activity) {
        onScreen = false
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    companion object {
        @Volatile
        var onScreen = false
            private set
    }
}
