package com.fleetpulse.phonegps

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class QueueBatchTest {
    private val stop = QueueRow(
        seq = 502,
        session = "s1",
        kind = RowKind.STOP,
        body = """{"stoppedAt":"2026-12-20T10:05:00Z"}""",
        capturedAt = "2026-12-20T10:05:00Z",
    )

    private fun pointRow(seq: Long) = QueueRow(
        seq = seq,
        session = "s1",
        kind = RowKind.POINT,
        body = """{"lat":4.6,"lon":-74.07,"recordedAt":"2026-12-20T10:00:00Z"}""",
        capturedAt = "2026-12-20T10:00:00Z",
    )

    @Test
    fun sendsPointsInBatchesOf500BeforeStop() {
        var pending = (1L..501L).map { pointRow(it) } + stop

        val first = QueueBatch.select(pending)
        assertEquals((1L..500L).toList(), first.map { it.seq })
        pending = pending.drop(first.size)

        val second = QueueBatch.select(pending)
        assertEquals(listOf(501L), second.map { it.seq })
        pending = pending.drop(second.size)

        assertEquals(listOf(stop), QueueBatch.select(pending))
    }

    @Test
    fun sendsStopAloneWhenAtHead() {
        val pending = listOf(stop, pointRow(503), pointRow(504))
        assertEquals(listOf(stop), QueueBatch.select(pending))
    }

    @Test
    fun sendsAnSosAloneWhenAtHead() {
        val sos = stop.copy(seq = 505, kind = RowKind.SOS)
        assertEquals(listOf(sos), QueueBatch.select(listOf(sos, pointRow(503), pointRow(504))))
    }

    @Test
    fun theAnswerOfTheDriverGoesBetweenThePositions() {
        val answer = stop.copy(seq = 503, kind = RowKind.ABOARD)
        assertEquals(listOf(502L), QueueBatch.select(listOf(pointRow(502), answer, pointRow(504))).map { it.seq })
        assertEquals(listOf(answer), QueueBatch.select(listOf(answer, pointRow(504))))
    }

    @Test
    fun pointJsonOmitsMissingSpeedAndHeading() {
        val point = Point(lat = 4.6, lon = -74.07, recordedAt = "2026-12-20T10:15:30Z")
        val json = JSONObject(point.toJson())
        assertEquals(4.6, json.getDouble("lat"), 0.0)
        assertEquals(-74.07, json.getDouble("lon"), 0.0)
        assertEquals("2026-12-20T10:15:30Z", json.getString("recordedAt"))
        assertFalse(json.has("speed"))
        assertFalse(json.has("heading"))
        assertFalse(json.has("battery"))
    }

    @Test
    fun pointJsonIncludesSpeedAndHeadingWhenPresent() {
        val point = Point(
            lat = 4.6,
            lon = -74.07,
            recordedAt = "2026-12-20T10:15:30Z",
            speed = 42.5,
            heading = 180.0,
        )
        val json = JSONObject(point.toJson())
        assertEquals(42.5, json.getDouble("speed"), 0.0)
        assertEquals(180.0, json.getDouble("heading"), 0.0)
    }
}
