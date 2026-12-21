package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.PaymentRecord;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.util.Optional;
import java.util.UUID;

/** Persists the subscription state of an account (FTW-77). */
public interface SubscriptionPort {
    Optional<Subscription> findBySubject(String subject);

    Optional<Subscription> findById(UUID accountId);

    Optional<Subscription> findByStripeCustomerOrSubscription(String customerId, String subscriptionId);

    Optional<String> findAdminEmail(String subject);

    void save(Subscription subscription);

    /** Saves the event id once and the account change in one transaction; false if repeated. */
    boolean applyEvent(PaymentRecord payment, Subscription subscription);
}
