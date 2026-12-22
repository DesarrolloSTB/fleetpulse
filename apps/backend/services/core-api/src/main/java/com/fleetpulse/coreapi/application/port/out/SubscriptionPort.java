package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/** Persists the subscription state of an account (FTW-77). */
public interface SubscriptionPort {
    Optional<Subscription> findBySubject(String subject);

    Optional<Subscription> findById(UUID accountId);

    Optional<Subscription> findByStripeCustomerOrSubscription(String customerId, String subscriptionId);

    Optional<String> findAdminEmail(String subject);

    /** GRACE or READ_ONLY accounts whose grace_until has been reached at {@code now}. */
    List<Subscription> findDueForAdvance(Instant now);

    void save(Subscription subscription);

    /**
     * Locks the account row of the event, reads its latest state, applies {@code change} and saves
     * the account and the payment row in one transaction (FTW-77 review 5): concurrent events and
     * the daily job serialize on the row instead of overwriting each other. False if the event is
     * unknown (no account) or its event id was already applied.
     */
    boolean applyEvent(PaymentNotification event, Function<Subscription, Subscription> change);

    /**
     * Locks the account row, applies {@code change} to its latest state and saves; false if the
     * account is gone or the change did not move it. Used by the daily job so a payment event that
     * arrived after the due list was read is not overwritten.
     */
    boolean applyLockedChange(UUID accountId, Function<Subscription, Subscription> change);

    /** The last signup checkout session issued to the account, when there is one (FTW-77 review 7). */
    Optional<String> findOpenCheckoutSession(UUID accountId);

    /** Remembers the signup checkout session issued to the account. */
    void saveOpenCheckoutSession(UUID accountId, @Nullable String sessionId);
}