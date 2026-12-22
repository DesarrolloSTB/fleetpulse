package com.fleetpulse.coreapi.domain.account;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * What a checkout session must charge for (FTW-77). {@code amount} is the total in dollars for a
 * one-time charge; a subscription checkout builds its monthly items from the plan and charges
 * {@code newGpsDevices} once.
 */
public record CheckoutRequest(
        UUID accountId,
        String customerId,
        String customerEmail,
        Plan plan,
        int phoneVehicles,
        int gpsVehicles,
        int newGpsDevices,
        BigDecimal amount,
        boolean subscription) {
}
