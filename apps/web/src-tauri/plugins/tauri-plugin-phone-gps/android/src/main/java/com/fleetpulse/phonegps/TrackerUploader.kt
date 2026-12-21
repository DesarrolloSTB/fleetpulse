package com.fleetpulse.phonegps

import android.content.Context
import java.io.IOException

enum class DrainResult { DONE, RETRY, STOPPED }

// Sends the offline queue in capture order until it is empty or an answer stops the drain.
object TrackerUploader {
    private val lock = Any()

    fun drain(context: Context): DrainResult =
        synchronized(lock) { drainLocked(context.applicationContext) }

    private fun drainLocked(context: Context): DrainResult {
        val store = LinkStore(context)
        val queue = TrackingQueue(context)
        while (true) {
            val link = try {
                store.load()
            } catch (_: IOException) {
                null
            }
            if (link == null) {
                queue.clear()
                return DrainResult.DONE
            }
            val batch = queue.next()
            if (batch.isEmpty()) return DrainResult.DONE
            val head = batch.first()
            val status = try {
                if (head.kind == RowKind.POINT) {
                    TrackerClient.postPositions(link, positionsBody(batch))
                } else {
                    TrackerClient.postStop(link, head.body)
                }
            } catch (_: IOException) {
                null
            }
            when (UploadOutcome.decide(head.kind, status)) {
                UploadOutcome.REMOVE -> queue.remove(batch.map { it.seq })
                UploadOutcome.HOLD -> return DrainResult.STOPPED
                UploadOutcome.REVOKED -> {
                    queue.clear()
                    store.clear()
                    return DrainResult.STOPPED
                }
                UploadOutcome.RETRY -> return DrainResult.RETRY
            }
        }
    }
}
