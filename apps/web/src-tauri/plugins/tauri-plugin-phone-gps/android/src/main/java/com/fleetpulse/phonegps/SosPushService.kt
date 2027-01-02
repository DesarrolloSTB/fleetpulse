package com.fleetpulse.phonegps

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Android starts it with a message of the server, also when the app is closed (FTW-120). */
class SosPushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val alert = AlertMessage.from(message.data) ?: return
        if (!alert.open) return AlertNotification.clear(this, alert.alertId)
        // A link that cannot be read must not stop the alarm.
        val linkedVehicleId = runCatching { LinkStore(this).loadTarget()?.vehicleId }.getOrNull()
        if (SosPhone.isOn(this) && alert.rings(linkedVehicleId, FleetApp.onScreen)) AlertNotification.show(this, alert)
    }
}
