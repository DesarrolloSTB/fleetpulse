package com.fleetpulse.phonegps

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.ResultReceiver
import androidx.core.content.IntentCompat
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.work.ExistingWorkPolicy
import java.io.IOException
import java.time.Instant
import java.util.UUID

class LocationTrackingService : Service() {
    private val queue by lazy { TrackingQueue(this) }
    private val state by lazy { TrackingState(this) }
    private var updates: TrackingUpdates? = null
        set(value) {
            field = value
            running = value != null
        }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
        } else if (updates == null) {
            val plate = intent?.takeIf { it.action == ACTION_START }?.getStringExtra(EXTRA_PLATE)
            startTracking(plate)
        }
        intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_REPLY, ResultReceiver::class.java) }?.let { reply ->
            val collecting = updates != null
            TrackingUpdates.executor.execute { reply.send(if (collecting) 1 else 0, null) }
        }
        return START_STICKY
    }

    private fun startTracking(plate: String?) {
        val link = try {
            LinkStore(this).load()
        } catch (_: IOException) {
            stopSelf()
            return
        }
        if (link == null) {
            state.clear()
            stopSelf()
            return
        }

        val saved = state.load()
        val session = saved ?: plate?.let { ActiveSession(UUID.randomUUID().toString(), it) }
        if (session == null) {
            stopSelf()
            return
        }
        try {
            ServiceCompat.startForeground(
                this,
                TrackingNotification.ID,
                TrackingNotification.build(this, session.plate),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (_: SecurityException) {
            stopTracking()
            return
        } catch (error: IllegalStateException) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                error !is ForegroundServiceStartNotAllowedException
            ) throw error
            stopTracking()
            return
        }

        if (saved == null) {
            TrackingUpdates.executor.execute { queue.startSession(session.id) }
            state.save(session)
        }
        val current = TrackingUpdates(applicationContext, session.id, queue)
        updates = current
        TrackingCheckWorker.schedule(this)
        try {
            current.start(::stopTracking)
        } catch (_: SecurityException) {
            stopTracking()
        }
    }

    private fun stopTracking() {
        val current = updates
        updates = null
        current?.cancel()
        val id = current?.session ?: state.load()?.id
        if (id != null) {
            val stoppedAt = Instant.now().toString()
            TrackingUpdates.executor.execute {
                queue.addStop(id, stoppedAt)
                // The stop time must not wait for the retry time of an earlier failure.
                UploadWorker.schedule(this, ExistingWorkPolicy.REPLACE)
            }
        }
        state.clear()
        AboardNotification.clear(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        updates?.cancel()
        updates = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.fleetpulse.phonegps.action.START"
        const val ACTION_STOP = "com.fleetpulse.phonegps.action.STOP"
        const val EXTRA_REPLY = "reply"
        const val EXTRA_PLATE = "plate"

        @Volatile
        var running = false
            private set

        /** The server refused the link: the phone stops using the location, and the driver knows it. */
        fun endRevoked(context: Context) {
            val state = TrackingState(context)
            val plate = state.load()?.plate ?: return
            state.clear()
            context.stopService(Intent(context, LocationTrackingService::class.java))
            AboardNotification.clear(context)
            TrackingNotification.showEnded(context, plate)
        }
    }
}
