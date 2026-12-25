package com.fleetpulse.phonegps

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadPaceTest {
    private val pace = UploadPace()

    @Test
    fun sendsWithEachPointWhenThePhoneIsTheGps() {
        assertTrue(pace.isTime(0))
        assertTrue(pace.isTime(10_000))
    }

    @Test
    fun sendsOncePerMinuteOnStandbyAndAgainWithEachPointAfterIt() {
        pace.standby = true
        assertTrue(pace.isTime(5_000))
        assertFalse(pace.isTime(64_000))
        assertTrue(pace.isTime(65_000))

        pace.standby = false
        assertTrue(pace.isTime(66_000))
    }
}
