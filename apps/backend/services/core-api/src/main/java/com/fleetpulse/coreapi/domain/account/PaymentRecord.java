package com.fleetpulse.coreapi.domain.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Payment row created once per processed gateway event (FTW-77). */
public record PaymentRecord(
        UUID accountId,
        String eventId,
        BigDecimal amount,
        String currency,
        Status status,
        Instant paidAt) {

    public enum Status { PAID, FAILED, PENDING }
}
