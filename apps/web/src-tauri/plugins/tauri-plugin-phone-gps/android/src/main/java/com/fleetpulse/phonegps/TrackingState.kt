package com.fleetpulse.phonegps

import android.content.Context

data class ActiveSession(val id: String, val plate: String)

// Small store without secrets, so a restarted service and the app know the active session.
class TrackingState(context: Context) {
    private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun load(): ActiveSession? {
        val id = prefs.getString(KEY_SESSION, null) ?: return null
        val plate = prefs.getString(KEY_PLATE, null) ?: return null
        return ActiveSession(id, plate)
    }

    fun save(active: ActiveSession) {
        prefs.edit()
            .putString(KEY_SESSION, active.id)
            .putString(KEY_PLATE, active.plate)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val FILE_NAME = "tracking-state"
        const val KEY_SESSION = "session"
        const val KEY_PLATE = "plate"
    }
}
