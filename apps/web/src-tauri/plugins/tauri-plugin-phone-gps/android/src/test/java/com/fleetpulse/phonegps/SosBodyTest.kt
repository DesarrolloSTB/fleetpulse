package com.fleetpulse.phonegps

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SosBodyTest {
    private val point = Point(lat = -0.22, lon = -78.51, recordedAt = "2026-12-25T20:00:00Z", battery = 80)

    @Test
    fun theBodyHasThePositionWithItsTime() {
        val body = JSONObject(sosBody("id-1", "2026-12-25T20:00:05Z", point))

        assertEquals("id-1", body.getString("clientId"))
        assertEquals("2026-12-25T20:00:05Z", body.getString("sentAt"))
        assertEquals(-0.22, body.getDouble("lat"), 0.0)
        assertEquals("2026-12-25T20:00:00Z", body.getString("positionAt"))
        assertFalse(body.has("battery"))
    }

    @Test
    fun theDriverReadsThePlateAndThePositionWhenItIsKnown() {
        assertEquals("ABC-1234, -0.22000, -78.51000", sosPlace("ABC-1234", sosBody("id-1", "now", point)))
        assertEquals("ABC-1234", sosPlace("ABC-1234", sosBody("id-1", "now", null)))
        assertEquals("-0.22000, -78.51000", sosPlace(null, sosBody("id-1", "now", point)))
    }
}
