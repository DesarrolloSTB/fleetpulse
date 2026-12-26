package com.fleetpulse.phonegps

import android.app.Activity
import android.app.UiModeManager
import android.os.Build
import android.webkit.WebView

// The sign-in page has no data-theme, so it changes nothing.
private const val CHOSEN = """document.documentElement.dataset.theme && (localStorage.getItem("fleetpulse-theme") ?? "phone")"""

/**
 * Android remembers when the user chose the dark theme, and the next opening starts dark. Any other opening
 * has the colors of the phone: Xiaomi paints a light one gray while the phone is dark (FTW-301).
 */
internal fun rememberTheme(activity: Activity, webView: WebView) {
    if (Build.VERSION.SDK_INT < 31) return
    webView.evaluateJavascript(CHOSEN) { theme ->
        if (theme == "null") return@evaluateJavascript
        val night = if (theme == "\"dark\"") UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_AUTO
        activity.getSystemService(UiModeManager::class.java).setApplicationNightMode(night)
    }
}
