package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SosMessageTest {
    private val data = mapOf("type" to "SOS", "open" to "true", "alertId" to "a1", "vehicleId" to "v1", "plate" to "ABC-1234")

    @Test
    fun readsTheMessageOfTheServer() {
        assertEquals(SosMessage("a1", "v1", "ABC-1234", open = true), SosMessage.from(data))
        assertFalse(SosMessage.from(data + ("open" to "false"))!!.open)
    }

    @Test
    fun ignoresAnotherMessage() {
        assertNull(SosMessage.from(data + ("type" to "NEWS")))
        assertNull(SosMessage.from(data - "vehicleId"))
    }

    @Test
    fun ringsWithTheAppClosed() {
        val sos = SosMessage.from(data)!!
        assertTrue(sos.rings(linkedVehicleId = null, onScreen = false))
        assertTrue(sos.rings(linkedVehicleId = "v2", onScreen = false))
    }

    @Test
    fun staysQuietInTheVehicleOnTheScreenAndWhenItIsAttended() {
        val sos = SosMessage.from(data)!!
        assertFalse(sos.rings(linkedVehicleId = "v1", onScreen = false))
        assertFalse(sos.rings(linkedVehicleId = null, onScreen = true))
        assertFalse(sos.copy(open = false).rings(linkedVehicleId = null, onScreen = false))
    }
}
