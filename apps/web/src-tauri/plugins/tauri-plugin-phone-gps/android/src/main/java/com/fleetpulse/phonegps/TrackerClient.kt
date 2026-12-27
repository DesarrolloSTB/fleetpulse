package com.fleetpulse.phonegps

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** The HTTP status, and whether the driver has to tell if they are in the truck (FTW-352). */
data class TrackerAnswer(val status: Int, val asks: Boolean)

// Sends queued rows to gps-gateway and returns its answer.
// The token only travels in the X-Tracker-Token header and nothing here logs bodies.
object TrackerClient {
    private const val TIMEOUT_MS = 15_000

    fun postPositions(link: StoredLink, body: String): TrackerAnswer = post(link, "positions", body)

    fun postStop(link: StoredLink, body: String): TrackerAnswer = post(link, "stop", body)

    fun postSos(link: StoredLink, body: String): TrackerAnswer = post(link, "sos", body)

    fun postAboard(link: StoredLink, body: String): TrackerAnswer = post(link, "aboard", body)

    private fun post(link: StoredLink, path: String, body: String): TrackerAnswer {
        val baseUrl = link.apiBaseUrl.trim().trimEnd('/')
        if (!PhoneLinkClient.isAllowedBaseUrl(baseUrl)) {
            throw IOException("API base URL must use https")
        }
        if (link.deviceId.isEmpty() || !link.deviceId.all { it in '0'..'9' }) {
            throw IOException("Invalid device id")
        }
        val url = URI("$baseUrl/v1/tracker/${link.deviceId}/$path").toURL()
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("X-Tracker-Token", link.trackerToken)
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            return TrackerAnswer(connection.responseCode, connection.getHeaderField("X-Tracker-Question") == "true")
        } finally {
            connection.disconnect()
        }
    }
}

// One JSON array with the point bodies in capture order.
internal fun positionsBody(rows: List<QueueRow>): String =
    rows.joinToString(separator = ",", prefix = "[", postfix = "]") { it.body }
