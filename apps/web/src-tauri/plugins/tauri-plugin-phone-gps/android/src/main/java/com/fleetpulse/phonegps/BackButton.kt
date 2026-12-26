package com.fleetpulse.phonegps

import android.app.Activity
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * With no screen to go back to, Back leaves the app open in the background, like the Home button. Android would close
 * the window, but the program stays open with the phone GPS, and the old page would keep running unseen (FTW-326).
 */
internal fun keepOpenOnBack(activity: Activity, webView: WebView) {
    val leave = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (webView.canGoBack()) webView.goBack() else activity.moveTaskToBack(true)
        }
    }
    (activity as ComponentActivity).onBackPressedDispatcher.addCallback(activity, leave)
}
