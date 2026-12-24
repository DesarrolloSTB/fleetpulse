package com.fleetpulse.phonegps

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackerClientTest {
    private fun pointRow(seq: Long, recordedAt: String) = QueueRow(
        seq = seq,
        session = "s1",
        kind = RowKind.POINT,
        body = """{"lat":4.6,"lon":-74.07,"recordedAt":"$recordedAt"}""",
        capturedAt = recordedAt,
    )

    @Test
    fun pointsBodyIsOneJsonArrayInCaptureOrder() {
        val rows = listOf(
            pointRow(1, "2026-12-20T10:00:00Z"),
            pointRow(2, "2026-12-20T10:00:10Z"),
        )

        val body = positionsBody(rows)
        val array = JSONArray(body)

        assertEquals(2, array.length())
        assertEquals("2026-12-20T10:00:00Z", array.getJSONObject(0).getString("recordedAt"))
        assertEquals("2026-12-20T10:00:10Z", array.getJSONObject(1).getString("recordedAt"))
        assertEquals(4.6, array.getJSONObject(0).getDouble("lat"), 0.0)
        assertEquals(-74.07, array.getJSONObject(0).getDouble("lon"), 0.0)
    }

    @Test
    fun singlePointIsStillAnArray() {
        val body = positionsBody(listOf(pointRow(1, "2026-12-20T10:00:00Z")))
        assertEquals(1, JSONArray(body).length())
    }
}
