package com.fleetpulse.phonegps

import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.util.UUID

data class LinkCredentials(val deviceId: String, val trackerToken: String)

class PhoneLinkException(message: String) : Exception(message)

object PhoneLinkClient {
    private const val TIMEOUT_MS = 15_000

    fun link(apiBaseUrl: String, vehicleId: String, jwt: String): LinkCredentials {
        val connection = openConnection(phoneUrl(apiBaseUrl, vehicleId), "POST", jwt)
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

    /** It says which phone it is: another one can be the GPS of the vehicle now (FTW-344). */
    fun unlink(target: LinkTarget, jwt: String) {
        val url = phoneUrl(target.apiBaseUrl, target.vehicleId, "?deviceId=${target.deviceId}")
        val connection = openConnection(url, "DELETE", jwt)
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
        return uri.host != null && uri.scheme.equals("https", ignoreCase = true)
    }

    internal fun phoneUrl(apiBaseUrl: String, vehicleId: String, query: String = ""): URL {
        val baseUrl = apiBaseUrl.trim().trimEnd('/')
        if (!isAllowedBaseUrl(baseUrl)) {
            throw PhoneLinkException("API base URL must use https")
        }
        // A UUID is safe in the path; anything else is rejected before any request.
        val vehicle = UUID.fromString(vehicleId)
        return URI("$baseUrl/v1/vehicles/$vehicle/phone$query").toURL()
    }

    private fun openConnection(url: URL, method: String, jwt: String): HttpURLConnection {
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
