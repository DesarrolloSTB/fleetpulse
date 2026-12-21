package com.fleetpulse.phonegps

import android.app.Activity
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executors

@InvokeArg
class LinkArgs {
    lateinit var vehicleId: String
    lateinit var plate: String
    lateinit var jwt: String
    lateinit var apiBaseUrl: String
}

@InvokeArg
class UnlinkArgs {
    lateinit var jwt: String
}

@TauriPlugin
class PhoneGpsPlugin(activity: Activity) : Plugin(activity) {
    private val context = activity.applicationContext
    private val executor = Executors.newSingleThreadExecutor()

    @Command
    fun link(invoke: Invoke) {
        executor.execute {
            try {
                val args = invoke.parseArgs(LinkArgs::class.java)
                val credentials = PhoneLinkClient.link(args.apiBaseUrl, args.vehicleId, args.jwt)
                // Queued points belong to the old link: its token is replaced, so they can never be sent.
                TrackingQueue(context).clear()
                LinkStore(context).save(
                    StoredLink(
                        deviceId = credentials.deviceId,
                        vehicleId = args.vehicleId,
                        plate = args.plate,
                        apiBaseUrl = args.apiBaseUrl,
                        trackerToken = credentials.trackerToken,
                    ),
                )
                invoke.resolve(linkState(linked = true, plate = args.plate))
            } catch (error: Exception) {
                invoke.reject(error.message ?: "Could not link the phone")
            }
        }
    }

    @Command
    fun unlink(invoke: Invoke) {
        executor.execute {
            try {
                val args = invoke.parseArgs(UnlinkArgs::class.java)
                val store = LinkStore(context)
                val current = store.loadTarget()
                if (current != null) {
                    PhoneLinkClient.unlink(current.apiBaseUrl, current.vehicleId, args.jwt)
                    store.clear()
                }
                invoke.resolve(linkState(linked = false, plate = null))
            } catch (error: Exception) {
                invoke.reject(error.message ?: "Could not unlink the phone")
            }
        }
    }

    @Command
    fun status(invoke: Invoke) {
        executor.execute {
            val current = try {
                LinkStore(context).load()
            } catch (_: IOException) {
                null
            }
            invoke.resolve(linkState(linked = current != null, plate = current?.plate))
        }
    }

    private fun linkState(linked: Boolean, plate: String?): JSObject {
        return JSObject().apply {
            put("state", "idle")
            put("linked", linked)
            put("plate", plate ?: JSONObject.NULL)
        }
    }
}
