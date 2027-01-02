package com.fleetpulse.phonegps

import android.Manifest.permission
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.WebView
import app.tauri.PermissionState
import app.tauri.annotation.Permission
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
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

@InvokeArg
class OpenLinkArgs {
    lateinit var url: String
}

@InvokeArg
class PermissionArgs {
    var permissions: List<String>? = null
}

@TauriPlugin(permissions = [
    Permission(alias = "location", strings = [permission.ACCESS_FINE_LOCATION, permission.ACCESS_COARSE_LOCATION]),
    Permission(alias = "notifications", strings = [permission.POST_NOTIFICATIONS]),
])
class PhoneGpsPlugin(private val activity: Activity) : Plugin(activity) {
    private var page: WebView? = null
    private val context = activity.applicationContext
    private val tracking = TrackingControl(context)
    private val settings = PhoneSettings(activity)
    private val executor = Executors.newSingleThreadExecutor()

    /** Continues the tracking that a restart of the phone interrupted, on any screen of the app (FTW-272). */
    override fun load(webView: WebView) {
        // Like a native app: no scroll bar, and the bottom bar does not move when the page ends (FTW-298).
        webView.isVerticalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        page = webView
        // The F of the window is seen until the first drawing of the page (FTW-301).
        webView.setBackgroundColor(Color.TRANSPARENT)
        keepOpenOnBack(activity, webView)
        executor.execute { runCatching { tracking.status() } }
    }

    override fun onPause() {
        page?.let { rememberTheme(activity, it) }
    }

    override fun getPermissionStates(): Map<String, PermissionState> {
        val states = super.getPermissionStates()
        return if (Build.VERSION.SDK_INT >= 33) states else states + ("notifications" to PermissionState.GRANTED)
    }

    override fun requestPermissions(invoke: Invoke) {
        if (Build.VERSION.SDK_INT >= 33) return super.requestPermissions(invoke)
        val aliases = invoke.parseArgs(PermissionArgs::class.java).permissions
        when {
            aliases == null || "location" in aliases -> requestPermissionForAlias("location", invoke, "checkPermissions")
            "notifications" in aliases -> checkPermissions(invoke)
            else -> invoke.reject("Unknown permission alias")
        }
    }

    private fun run(invoke: Invoke, command: () -> Unit) {
        executor.execute {
            try {
                command()
                invoke.resolve(tracking.status())
            } catch (error: Exception) {
                invoke.reject(error.message ?: "Phone GPS command failed")
            }
        }
    }

    @Command
    fun status(invoke: Invoke) = run(invoke) {}

    @Command
    fun start(invoke: Invoke) = run(invoke) {
        tracking.start()
        settings.askForBattery()
    }

    @Command
    fun askBattery(invoke: Invoke) = run(invoke) { settings.askForBattery() }

    @Command
    fun openAutostart(invoke: Invoke) = run(invoke) { settings.openAutostart() }

    /** Opens the dialer (FTW-187) or the email app (FTW-281). The person calls or sends, so the app needs no permission. */
    @Command
    fun openLink(invoke: Invoke) = run(invoke) {
        val link = Uri.parse(invoke.parseArgs(OpenLinkArgs::class.java).url)
        activity.startActivity(Intent(if (link.scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_SENDTO, link))
    }

    @Command
    fun stop(invoke: Invoke) = run(invoke) { tracking.stop() }

    @Command
    fun startSos(invoke: Invoke) = executor.execute {
        try {
            invoke.resolve(JSObject().put("phoneId", SosPhone.start(context)))
        } catch (error: Exception) {
            invoke.reject(error.message ?: "Firebase did not answer")
        }
    }

    /** The vehicle of the notification that the person touched, only once. */
    @Command
    fun takeSos(invoke: Invoke) = invoke.resolve(JSObject().put("vehicleId", AlertNotification.takeTouched()))

    @Command
    fun clearSession(invoke: Invoke) = run(invoke) {
        SosPhone.stop(context)
        tracking.stop()
        UploadWorker.cancel(context)
        TrackingQueue(context).clear()
        LinkStore(context).clear()
        TrackingState(context).clear()
    }

    @Command
    fun link(invoke: Invoke) = run(invoke) {
        val args = invoke.parseArgs(LinkArgs::class.java)
        tracking.stop()
        val credentials = PhoneLinkClient.link(args.apiBaseUrl, args.vehicleId, args.jwt)
        TrackingQueue(context).clear()
        LinkStore(context).save(StoredLink(
            deviceId = credentials.deviceId,
            vehicleId = args.vehicleId,
            plate = args.plate,
            apiBaseUrl = args.apiBaseUrl,
            trackerToken = credentials.trackerToken,
        ))
    }

    @Command
    fun unlink(invoke: Invoke) = run(invoke) {
        val args = invoke.parseArgs(UnlinkArgs::class.java)
        tracking.stop()
        val store = LinkStore(context)
        store.loadTarget()?.let { PhoneLinkClient.unlink(it, args.jwt) }
        store.clear()
    }
}
