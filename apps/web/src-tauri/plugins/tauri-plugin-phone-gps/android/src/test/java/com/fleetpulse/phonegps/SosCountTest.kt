package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SosCountTest {
    @Test
    fun aSecondTouchWhileItCountsSendsOneSos() {
        val sent = AtomicInteger()
        val done = CountDownLatch(1)
        val count = SosCount(delayMs = 100)

        assertTrue(count.start { sent.incrementAndGet(); done.countDown() })
        assertFalse(count.start { sent.incrementAndGet() })

        assertTrue(done.await(5, TimeUnit.SECONDS))
        Thread.sleep(150)
        assertEquals(1, sent.get())
    }

    @Test
    fun cancelSendsNothingAndTheNextTouchCountsAgain() {
        val sent = CountDownLatch(1)
        val count = SosCount(delayMs = 100, doubleTouchMs = 0)
        assertFalse(count.cancel())

        count.start { throw AssertionError("canceled") }
        assertTrue(count.cancel())

        assertTrue(count.start { sent.countDown() })
        assertTrue(sent.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun aDoubleTouchDoesNotCancel() {
        val sent = CountDownLatch(1)
        val count = SosCount(delayMs = 200, doubleTouchMs = 100)

        count.start { sent.countDown() }
        assertFalse(count.cancel())

        assertTrue(sent.await(5, TimeUnit.SECONDS))
    }
}
