package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLinkClientTest {
    @Test
    fun parseLinkResponseKeepsLeadingZeros() {
        val credentials = PhoneLinkClient.parseLinkResponse(
            """{"deviceId":"000123456789012","trackerToken":"token-value"}""",
        )
        assertEquals("000123456789012", credentials.deviceId)
        assertEquals("token-value", credentials.trackerToken)
    }

    @Test
    fun parseLinkResponseRejectsMissingFields() {
        val error = runCatching {
            PhoneLinkClient.parseLinkResponse("""{"deviceId":"000123456789012"}""")
        }.exceptionOrNull()
        assertEquals("Invalid link response", error?.message)
    }

    @Test
    fun baseUrlAllowsHttpsAndLocalTestHosts() {
        assertTrue(PhoneLinkClient.isAllowedBaseUrl("https://fleetpulse.example.com/api"))
        assertTrue(PhoneLinkClient.isAllowedBaseUrl("http://10.0.2.2:8081/api"))
        assertTrue(PhoneLinkClient.isAllowedBaseUrl("http://localhost:8081/api"))
    }

    @Test
    fun baseUrlRejectsPlainHttpAndLookalikeHosts() {
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://fleetpulse.example.com/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://localhost.example.com/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://10.0.2.2.example.com/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("ftp://fleetpulse.example.com/api"))
    }
}
