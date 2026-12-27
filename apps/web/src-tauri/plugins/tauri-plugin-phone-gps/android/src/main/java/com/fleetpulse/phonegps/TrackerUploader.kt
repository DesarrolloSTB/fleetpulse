package com.fleetpulse.phonegps

import android.content.Context
import java.io.IOException

enum class DrainResult { DONE, RETRY, STOPPED }

// Sends the offline queue in capture order until it is empty or an answer stops the drain.
object TrackerUploader {
    private val lock = Any()

    fun drain(context: Context): DrainResult =
        synchronized(lock) {
            try {
                drainLocked(context.applicationContext)
            } catch (_: IOException) {
                DrainResult.RETRY // the link could not be read now: the positions stay in the queue
            }
        }

    private fun drainLocked(context: Context): DrainResult {
        val store = LinkStore(context)
        val queue = TrackingQueue(context)
        var limit = QueueBatch.MAX_BATCH_SIZE
        while (true) {
            val link = store.load()
            if (link == null) {
                queue.clear()
                return DrainResult.DONE
            }
            val batch = queue.next().take(limit)
            if (batch.isEmpty()) return DrainResult.DONE
            val head = batch.first()
            val answer = try {
                when (head.kind) {
                    RowKind.POINT -> TrackerClient.postPositions(link, positionsBody(batch))
                    RowKind.STOP -> TrackerClient.postStop(link, head.body)
                    RowKind.SOS -> TrackerClient.postSos(link, head.body)
                    RowKind.ABOARD -> TrackerClient.postAboard(link, head.body)
                }
            } catch (_: IOException) {
                null
            }
            when (UploadOutcome.decide(head.kind, answer?.status)) {
                UploadOutcome.REMOVE -> {
                    queue.remove(batch.map { it.seq })
                    // The last positions can go out after the driver stops the tracking.
                    if (head.kind == RowKind.POINT) {
                        val asks = answer?.asks == true && LocationTrackingService.running
                        AboardNotification.update(context, link.plate, asks)
                    }
                    if (head.kind == RowKind.SOS) SosNotification.showSent(context, sosPlace(link.plate, head.body))
                }
                // One bad point makes the server refuse the whole batch: smaller batches find it (FTW-274).
                UploadOutcome.REFUSED -> if (batch.size > 1) {
                    limit = batch.size / 2
                } else {
                    if (head.kind == RowKind.SOS) SosNotification.showNotSent(context, sosPlace(link.plate, head.body))
                    queue.remove(listOf(head.seq))
                    limit = QueueBatch.MAX_BATCH_SIZE
                }
                // The answer can be about an old link: the user may have linked the phone again meanwhile.
                UploadOutcome.REVOKED -> if (store.load() == link) {
                    // Another phone took its place in the middle of an emergency: the driver has to call (FTW-344).
                    if (head.kind == RowKind.SOS) SosNotification.showNotSent(context, sosPlace(link.plate, head.body))
                    LocationTrackingService.endRevoked(context)
                    queue.clear()
                    store.clear()
                    return DrainResult.STOPPED
                }
                UploadOutcome.RETRY -> return DrainResult.RETRY
            }
        }
    }
}
