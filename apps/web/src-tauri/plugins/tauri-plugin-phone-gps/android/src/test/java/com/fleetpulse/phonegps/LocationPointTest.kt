package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationPointTest {
    @Test
    fun convertsMetersPerSecondToKilometersPerHour() {
        val point = LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, 10f, 90f, 42)

        assertEquals(36.0, point.speed!!, 0.001)
        assertEquals(90.0, point.heading!!, 0.001)
        assertEquals(42, point.battery)
    }

    @Test
    fun leavesSpeedAndHeadingEmptyWhenMissing() {
        val point = LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, null, null, null)

        assertNull(point.speed)
        assertNull(point.heading)
    }

    @Test
    fun sendsTheErrorOfThePositionInWholeMeters() {
        assertEquals(9, LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, null, null, null, 8.6f).accuracy)
        assertNull(LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, null, null, null).accuracy)
    }

    @Test
    fun leavesTheBatteryEmptyWhenAndroidDoesNotKnowIt() {
        assertNull(LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, null, null, Int.MIN_VALUE).battery)
        assertEquals(0, LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, null, null, 0).battery)
    }

    @Test
    fun refusesAFixThatCanBeFarFromThePhone() {
        assertTrue(LocationPoint.isAccurate(12f))
        assertTrue(LocationPoint.isAccurate(100f))
        assertFalse(LocationPoint.isAccurate(100.1f))
        assertFalse(LocationPoint.isAccurate(null))
    }

    @Test
    fun recordsCaptureTimeInUtc() {
        val point = LocationPoint.toPoint(4.6, -74.07, 1_700_000_000_000, null, null, null)

        assertEquals("2023-11-14T22:13:20Z", point.recordedAt)
        assertEquals(4.6, point.lat, 0.0)
        assertEquals(-74.07, point.lon, 0.0)
    }
}
