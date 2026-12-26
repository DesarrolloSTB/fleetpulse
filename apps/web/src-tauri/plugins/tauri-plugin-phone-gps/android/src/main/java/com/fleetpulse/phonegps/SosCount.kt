package com.fleetpulse.phonegps

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Waits before the SOS goes out, so a touch by mistake can be canceled (FTW-287). */
internal class SosCount(private val delayMs: Long = DELAY_MS, private val doubleTouchMs: Long = 1_000L) {
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private var waiting: ScheduledFuture<*>? = null

    /** False when it already counts: a second touch does not send a second SOS. */
    @Synchronized
    fun start(send: () -> Unit): Boolean {
        if (waiting?.isDone == false) return false
        waiting = timer.schedule(send, delayMs, TimeUnit.MILLISECONDS)
        return true
    }

    /**
     * False when there is nothing to cancel, or the SOS is already on its way. "Cancel" opens where "SOS" was, so in the
     * first moment a touch is the second one of a nervous hand.
     */
    @Synchronized
    fun cancel(): Boolean {
        val sos = waiting ?: return false
        return sos.getDelay(TimeUnit.MILLISECONDS) <= delayMs - doubleTouchMs && sos.cancel(false)
    }

    companion object {
        const val DELAY_MS = 5_000L
    }
}
