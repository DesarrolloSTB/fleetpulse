package com.fleetpulse.phonegps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertMessageTest {
    private val data = mapOf("type" to "SOS", "open" to "true", "alertId" to "a1", "vehicleId" to "v1", "plate" to "ABC-1234")
    private val moved = data + mapOf("type" to "MOVED", "watched" to "true")

    private fun read(data: Map<String, String>) = AlertMessage.from(data)!!

    @Test
    fun readsTheMessageOfTheServer() {
        assertEquals(AlertMessage(AlertKind.SOS, "a1", "v1", "ABC-1234", watched = false, open = true), read(data))
        assertFalse(read(data + ("open" to "false")).open)
        assertTrue(read(moved).watched)
    }

    @Test
    fun ignoresAnotherMessage() {
        assertNull(AlertMessage.from(data + ("type" to "NEWS")))
        assertNull(AlertMessage.from(data - "vehicleId"))
    }

    @Test
    fun ringsWithTheAppClosed() {
        assertTrue(read(data).rings(linkedVehicleId = null, onScreen = false))
        assertTrue(read(data).rings(linkedVehicleId = "v2", onScreen = false))
    }

    @Test
    fun anSosStaysQuietInTheVehicleOnTheScreenAndWhenItIsAttended() {
        assertFalse(read(data).rings(linkedVehicleId = "v1", onScreen = false))
        assertFalse(read(data).rings(linkedVehicleId = null, onScreen = true))
        assertFalse(read(data + ("open" to "false")).rings(linkedVehicleId = null, onScreen = false))
    }

    @Test
    fun aTheftRingsInEveryPhoneUntilItCloses() {
        assertTrue(read(moved).rings(linkedVehicleId = "v1", onScreen = true))
        assertFalse(read(moved + ("open" to "false")).rings(linkedVehicleId = null, onScreen = false))
    }

    @Test
    fun onlyAVehicleOnWatchSoundsLikeAnAlarm() {
        val unplugged = data + ("type" to "POWER_CUT")
        assertEquals(AlertChannel.SOS, read(data + ("watched" to "true")).channel)
        assertEquals(AlertChannel.WATCHED, read(moved).channel)
        assertEquals(AlertChannel.WATCHED, read(data + ("type" to "ENGINE_ON")).channel)
        assertEquals(AlertChannel.WATCHED, read(unplugged + ("watched" to "true")).channel)
        assertEquals(AlertChannel.UNPLUGGED, read(unplugged).channel)
    }

    @Test
    fun theTitleSaysWhatHappensAndToWhichVehicle() {
        assertEquals(
            listOf("SOS · ABC-1234", "Moving · ABC-1234", "Engine on · ABC-1234", "GPS unplugged · ABC-1234"),
            AlertKind.entries.map { it.title("ABC-1234") },
        )
    }
}
