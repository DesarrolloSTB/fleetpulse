package com.fleetpulse.phonegps

/** What the server sends when an SOS opens, and when somebody attends it (FTW-120). */
internal data class SosMessage(val alertId: String, val vehicleId: String, val plate: String, val open: Boolean) {
    /** The phone that is the GPS of the vehicle is with the person who asks for help. On the screen the red band is enough. */
    fun rings(linkedVehicleId: String?, onScreen: Boolean) = open && !onScreen && vehicleId != linkedVehicleId

    companion object {
        fun from(data: Map<String, String>): SosMessage? {
            if (data["type"] != "SOS") return null
            return SosMessage(
                alertId = data["alertId"] ?: return null,
                vehicleId = data["vehicleId"] ?: return null,
                plate = data["plate"].orEmpty(),
                open = data["open"] == "true",
            )
        }
    }
}
