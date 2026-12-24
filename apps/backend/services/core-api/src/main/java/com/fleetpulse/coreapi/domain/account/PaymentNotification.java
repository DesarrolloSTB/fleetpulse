package com.fleetpulse.coreapi.domain.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Verified Stripe event mapped to the facts the subscription needs (FTW-77). Pure Java. */
public record PaymentNotification(
        String eventId,
        Type type,
        Instant createdAt,
        UUID accountId,
        String stripeCustomerId,
        String stripeSubscriptionId,
        Plan plan,
        Integer phoneVehicles,
        Integer gpsVehicles,
        BigDecimal amount,
        String currency) {

    public enum Type {
        CHECKOUT_SESSION_COMPLETED,
        INVOICE_PAID,
        INVOICE_PAYMENT_FAILED,
        CUSTOMER_SUBSCRIPTION_DELETED
    }
}
