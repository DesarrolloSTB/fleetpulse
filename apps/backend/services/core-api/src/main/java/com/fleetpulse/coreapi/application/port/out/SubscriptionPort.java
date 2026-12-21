package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.PaymentRecord;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persists the subscription state of an account (FTW-77). */
public interface SubscriptionPort {
    Optional<Subscription> findBySubject(String subject);

    Optional<Subscription> findById(UUID accountId);

    Optional<Subscription> findByStripeCustomerOrSubscription(String customerId, String subscriptionId);

    Optional<String> findAdminEmail(String subject);

    /** GRACE or READ_ONLY accounts whose grace_until has been reached at {@code now}. */
    List<Subscription> findDueForAdvance(Instant now);

    void save(Subscription subscription);

    /** Saves the event id once and the account change in one transaction; false if repeated. */
    boolean applyEvent(PaymentRecord payment, Subscription subscription);
}
