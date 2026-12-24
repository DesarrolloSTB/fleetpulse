package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.Customer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Customers of an account; every operation is filtered by the account id. */
public interface CustomerPort {
    List<Customer> findByAccount(UUID accountId);

    Optional<Customer> findById(UUID accountId, UUID customerId);

    Customer create(UUID accountId, String name, @Nullable String email, @Nullable String phone);

    Optional<Customer> update(UUID accountId, UUID customerId, String name,
                              @Nullable String email, @Nullable String phone);

    boolean delete(UUID accountId, UUID customerId);
}
