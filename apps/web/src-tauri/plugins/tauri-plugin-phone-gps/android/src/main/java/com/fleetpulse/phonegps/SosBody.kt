package com.fleetpulse.phonegps

import org.json.JSONObject
import java.util.Locale

/** The SOS for gps-gateway. The id is made once, so a retry does not open a second SOS. */
internal fun sosBody(clientId: String, sentAt: String, point: Point?): String =
    JSONObject().put("clientId", clientId).put("sentAt", sentAt).apply {
        if (point != null) put("lat", point.lat).put("lon", point.lon).put("positionAt", point.recordedAt)
    }.toString()

/** What the driver reads out to 911: the plate and the position, when the phone knows them. */
internal fun sosPlace(plate: String?, body: String): String {
    val sos = JSONObject(body)
    val position = if (!sos.has("lat")) null else
        String.format(Locale.ROOT, "%.5f, %.5f", sos.getDouble("lat"), sos.getDouble("lon"))
    return listOfNotNull(plate, position).joinToString()
}
