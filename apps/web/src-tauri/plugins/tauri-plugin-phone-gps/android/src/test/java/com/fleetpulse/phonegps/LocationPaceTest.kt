package com.fleetpulse.phonegps

import com.fleetpulse.phonegps.LocationPace.Companion.FAST_MS
import com.fleetpulse.phonegps.LocationPace.Companion.SLOW_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationPaceTest {
    private val pace = LocationPace(movedAt = 0)

    @Test
    fun asksOncePerMinuteAfterThreeMinutesWithoutMoving() {
        assertFalse(pace.moves(170_000, 1.5f, 100f))
        assertEquals(FAST_MS, pace.next(179_999))
        assertEquals(SLOW_MS, pace.next(180_000))
    }

    @Test
    fun asksOftenAgainWithSpeed() {
        assertEquals(SLOW_MS, pace.next(600_000))
        assertTrue(pace.moves(660_000, 1.6f, 0f))
        assertEquals(FAST_MS, pace.next(839_999))
        assertEquals(SLOW_MS, pace.next(840_000))
    }

    @Test
    fun asksOftenAgainWhenThePositionWithoutSpeedIsFar() {
        assertFalse(pace.moves(600_000, null, 100f))
        assertEquals(SLOW_MS, pace.next(600_000))
        assertTrue(pace.moves(660_000, null, 101f))
        assertEquals(FAST_MS, pace.next(660_000))
    }
}
