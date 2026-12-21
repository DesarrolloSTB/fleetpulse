package com.fleetpulse.phonegps

import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.util.UUID

data class LinkCredentials(val deviceId: String, val trackerToken: String)

class PhoneLinkException(message: String) : Exception(message)

object PhoneLinkClient {
    private const val TIMEOUT_MS = 15_000

    fun link(apiBaseUrl: String, vehicleId: String, jwt: String): LinkCredentials {
        val connection = openConnection(apiBaseUrl, vehicleId, "POST", jwt)
        try {
            val status = connection.responseCode
            if (status == 404) throw PhoneLinkException("Vehicle not available")
            if (status != 201) throw PhoneLinkException("Link failed with status $status")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseLinkResponse(body)
        } finally {
            connection.disconnect()
        }
    }

    fun unlink(apiBaseUrl: String, vehicleId: String, jwt: String) {
        val connection = openConnection(apiBaseUrl, vehicleId, "DELETE", jwt)
        try {
            val status = connection.responseCode
            if (status != 204 && status != 404) {
                throw PhoneLinkException("Unlink failed with status $status")
            }
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseLinkResponse(body: String): LinkCredentials {
        val json = try {
            JSONObject(body)
        } catch (_: JSONException) {
            throw PhoneLinkException("Invalid link response")
        }
        val deviceId = json.opt("deviceId") as? String
        val trackerToken = json.opt("trackerToken") as? String
        if (deviceId.isNullOrEmpty() || trackerToken.isNullOrEmpty()) {
            throw PhoneLinkException("Invalid link response")
        }
        return LinkCredentials(deviceId, trackerToken)
    }

    internal fun isAllowedBaseUrl(apiBaseUrl: String): Boolean {
        val uri = try {
            URI(apiBaseUrl)
        } catch (_: URISyntaxException) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (scheme == "https") return true
        return scheme == "http" && (host == "10.0.2.2" || host == "localhost")
    }

    private fun openConnection(
        apiBaseUrl: String,
        vehicleId: String,
        method: String,
        jwt: String,
    ): HttpURLConnection {
        val baseUrl = apiBaseUrl.trim().trimEnd('/')
        if (!isAllowedBaseUrl(baseUrl)) {
            throw PhoneLinkException("API base URL must use https")
        }
        // A UUID is safe in the path; anything else is rejected before any request.
        val vehicle = UUID.fromString(vehicleId)
        val url = URI("$baseUrl/v1/vehicles/$vehicle/phone").toURL()
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.useCaches = false
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $jwt")
        if (method == "POST") {
            connection.doOutput = true
            connection.outputStream.use { }
        }
        return connection
    }
}
