package com.fleetpulse.phonegps

/** The alerts that ring on a phone. Short names: a closed notification has room for 25 letters with the plate. */
internal enum class AlertKind(private val text: String) {
    SOS("SOS"),
    MOVED("Moving"),
    ENGINE_ON("Engine on"),
    POWER_CUT("GPS unplugged");

    fun title(plate: String) = "$text · $plate"
}

/** What the server sends when an alert opens, and when it closes (FTW-120, FTW-354). */
internal data class AlertMessage(
    val kind: AlertKind,
    val alertId: String,
    val vehicleId: String,
    val plate: String,
    val watched: Boolean,
    val open: Boolean,
) {
    val channel
        get() = when {
            kind == AlertKind.SOS -> AlertChannel.SOS
            kind == AlertKind.POWER_CUT && !watched -> AlertChannel.UNPLUGGED
            else -> AlertChannel.WATCHED
        }

    /** An SOS is quiet on the screen, where the red band is, and on the phone of the person who asks for help. */
    fun rings(linkedVehicleId: String?, onScreen: Boolean) =
        open && (kind != AlertKind.SOS || (!onScreen && vehicleId != linkedVehicleId))

    companion object {
        fun from(data: Map<String, String>): AlertMessage? {
            return AlertMessage(
                kind = AlertKind.entries.find { it.name == data["type"] } ?: return null,
                alertId = data["alertId"] ?: return null,
                vehicleId = data["vehicleId"] ?: return null,
                plate = data["plate"].orEmpty(),
                watched = data["watched"] == "true",
                open = data["open"] == "true",
            )
        }
    }
}
