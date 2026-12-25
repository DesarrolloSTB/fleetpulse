package com.fleetpulse.phonegps

import android.app.PendingIntent
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat

/** Puts one button in the closed notification. Android shows the normal buttons only after the user opens it. */
internal fun NotificationCompat.Builder.withButton(
    context: Context,
    title: String,
    text: String?,
    label: String,
    onTouch: PendingIntent,
    countMs: Long? = null,
): NotificationCompat.Builder {
    val view = RemoteViews(context.packageName, R.layout.notification_button).apply {
        setTextViewText(R.id.notification_title, title)
        setTextViewText(R.id.notification_text, text)
        if (text == null) setViewVisibility(R.id.notification_text, View.GONE)
        if (countMs != null) {
            setChronometer(R.id.notification_text, SystemClock.elapsedRealtime() + countMs, "Goes out in %s", true)
            setChronometerCountDown(R.id.notification_text, true)
        }
        setTextViewText(R.id.notification_button, label)
        setOnClickPendingIntent(R.id.notification_button, onTouch)
    }
    return setContentTitle(title).setContentText(text)
        .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        .setCustomContentView(view)
}
