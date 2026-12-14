package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.Account;
import java.util.Optional;

/** Finds the account of a Keycloak user ({@code sub}). */
public interface AccountPort {
    Optional<Account> findBySubject(String subject);
}
