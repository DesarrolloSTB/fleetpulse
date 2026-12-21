package com.fleetpulse.phonegps

import android.app.Activity
import app.tauri.annotation.Command
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin

/** Android side of the phone-gps plugin; only reports its status for now. */
@TauriPlugin
class PhoneGpsPlugin(activity: Activity) : Plugin(activity) {
    @Command
    fun status(invoke: Invoke) {
        invoke.resolve(JSObject().apply {
            put("state", "idle")
            put("linked", false)
        })
    }
}
