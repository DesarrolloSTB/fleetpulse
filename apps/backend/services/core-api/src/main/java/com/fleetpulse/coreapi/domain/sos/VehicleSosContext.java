package com.fleetpulse.coreapi.domain.sos;

import com.fleetpulse.coreapi.domain.account.Plan;
import java.util.UUID;

/** Caller and vehicle context needed to authorize and record an SOS (FTW-186). */
public record VehicleSosContext(
        UUID callerUserId,
        UUID accountId,
        String callerRole,
        Plan accountPlan,
        UUID vehicleId,
        boolean drives,
        boolean owns,
        String plate) {
}
