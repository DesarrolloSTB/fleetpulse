package com.fleetpulse.phonegps

import org.json.JSONObject

data class Point(
    val lat: Double,
    val lon: Double,
    val recordedAt: String,
    val speed: Double? = null,
    val heading: Double? = null,
    val battery: Int? = null,
    val accuracy: Int? = null,
) {
    fun toJson(): String {
        return JSONObject().apply {
            put("lat", lat)
            put("lon", lon)
            put("recordedAt", recordedAt)
            if (speed != null) put("speed", speed)
            if (heading != null) put("heading", heading)
            if (battery != null) put("battery", battery)
            if (accuracy != null) put("accuracy", accuracy)
        }.toString()
    }
}

enum class RowKind { POINT, STOP, SOS, ABOARD }

data class QueueRow(
    val seq: Long,
    val session: String,
    val kind: RowKind,
    val body: String,
    val capturedAt: String,
)

object QueueBatch {
    const val MAX_BATCH_SIZE = 500

    // The head of the queue decides what is sent: points in capture order, or any other row alone.
    fun select(rows: List<QueueRow>): List<QueueRow> {
        val head = rows.firstOrNull() ?: return emptyList()
        if (head.kind != RowKind.POINT) return listOf(head)
        return rows.takeWhile { it.kind == RowKind.POINT }.take(MAX_BATCH_SIZE)
    }
}
