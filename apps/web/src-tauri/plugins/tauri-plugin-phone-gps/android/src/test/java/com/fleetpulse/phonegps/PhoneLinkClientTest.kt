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
    fun baseUrlAllowsHttps() {
        assertTrue(PhoneLinkClient.isAllowedBaseUrl("https://fleetpulse.example.com/api"))
    }

    @Test
    fun baseUrlRejectsPlainHttpAndLookalikeHosts() {
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://10.0.2.2:8081/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://localhost:8081/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://fleetpulse.example.com/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://localhost.example.com/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("http://10.0.2.2.example.com/api"))
        assertFalse(PhoneLinkClient.isAllowedBaseUrl("ftp://fleetpulse.example.com/api"))
    }

    @Test
    fun unlinkSaysWhichPhoneItIs() {
        val vehicle = "0d7bbd5e-6c39-4f8b-9c65-1f0f7f3f0a11"
        val url = PhoneLinkClient.phoneUrl("https://fleetpulse.example.com/api/", vehicle, "?deviceId=000000000000001")
        assertEquals("https://fleetpulse.example.com/api/v1/vehicles/$vehicle/phone?deviceId=000000000000001", url.toString())
    }
}
