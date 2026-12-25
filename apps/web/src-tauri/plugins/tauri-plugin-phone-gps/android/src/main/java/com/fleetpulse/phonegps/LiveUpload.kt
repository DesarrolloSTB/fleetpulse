package com.fleetpulse.phonegps

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// Sends the queue from the tracking service, with each new position. A scheduled job waits longer
// after each failure, so UploadWorker is only the backup for what could not be sent.
internal object LiveUpload {
    private const val MAX_AWAKE_MS = 60_000L
    private val executor = Executors.newSingleThreadExecutor()
    private val waiting = AtomicBoolean(false)

    val pace = UploadPace()

    fun start(context: Context) {
        if (!pace.isTime(SystemClock.elapsedRealtime())) return
        if (!waiting.compareAndSet(false, true)) return
        val awake = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fleetpulse:upload")
        awake.acquire(MAX_AWAKE_MS)
        executor.execute {
            waiting.set(false) // a position saved from here on asks for its own turn
            try {
                if (TrackerUploader.drain(context) == DrainResult.RETRY) UploadWorker.schedule(context)
            } finally {
                if (awake.isHeld) awake.release()
            }
        }
    }
}
