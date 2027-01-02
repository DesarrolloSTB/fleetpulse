package com.fleetpulse.phonegps

import android.content.Context
import androidx.core.content.edit
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.TimeUnit

/** This phone rings with the alerts while an admin or an owner is signed in (FTW-120, FTW-354). */
internal object SosPhone {
    /** The id of this phone for the server. Null: the app was built without the values of Firebase. */
    fun start(context: Context): String? {
        if (!hasFirebase(context)) return null
        Tasks.await(FirebaseMessaging.getInstance().register(), WAIT_SECONDS, TimeUnit.SECONDS)
        val id = Tasks.await(FirebaseInstallations.getInstance().id, WAIT_SECONDS, TimeUnit.SECONDS)
        store(context).edit { putBoolean(ON, true) }
        return id
    }

    /** At once and also without internet. When Firebase knows it, the server forgets the phone. */
    fun stop(context: Context) {
        store(context).edit { clear() }
        AlertNotification.clearAll(context)
        if (hasFirebase(context)) FirebaseMessaging.getInstance().unregister()
    }

    fun isOn(context: Context) = store(context).getBoolean(ON, false)

    private fun hasFirebase(context: Context) = FirebaseApp.getApps(context).isNotEmpty()

    private fun store(context: Context) = context.getSharedPreferences("sos-phone", Context.MODE_PRIVATE)

    private const val ON = "on"
    private const val WAIT_SECONDS = 20L
}
