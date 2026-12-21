package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.Subscription;
import java.util.Optional;

/** Persists the subscription state of an account (FTW-77). */
public interface SubscriptionPort {
    Optional<Subscription> findBySubject(String subject);

    Optional<String> findAdminEmail(String subject);

    void save(Subscription subscription);
}
