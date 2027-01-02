package com.fleetpulse.coreapi.domain.alert;

import java.util.List;
import java.util.UUID;

/**
 * An alert that some phones have to know: open, or closed after they rang (FTW-120, FTW-354).
 *
 * @param watched the vehicle has Watch on: its phones ring like an alarm
 */
public record PhoneAlert(UUID alertId, AlertType type, UUID vehicleId, String plate, boolean watched, boolean open,
                         List<String> phones) {
}
