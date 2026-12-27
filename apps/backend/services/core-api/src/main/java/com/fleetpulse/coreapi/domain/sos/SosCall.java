package com.fleetpulse.coreapi.domain.sos;

import java.util.List;
import java.util.UUID;

/** An SOS that some phones have to know: open, or attended after they rang. */
public record SosCall(UUID alertId, UUID vehicleId, String plate, boolean open, List<String> phones) {
}
