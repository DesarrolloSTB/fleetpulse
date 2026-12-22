package com.fleetpulse.coreapi.adapters.out.redis;

import com.fleetpulse.coreapi.domain.alert.Alert;
import java.util.UUID;

/** An alert that was opened or closed; it reaches Redis only after the commit. */
public record AlertChanged(UUID accountId, Alert alert) {
}
