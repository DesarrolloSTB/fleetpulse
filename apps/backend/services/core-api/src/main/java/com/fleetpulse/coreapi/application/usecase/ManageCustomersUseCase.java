package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.CustomerPort;
import com.fleetpulse.coreapi.domain.trip.Customer;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Lists and manages the customers of the admin's account. */
public class ManageCustomersUseCase {
    private final TripAccess access;
    private final CustomerPort customers;

    public ManageCustomersUseCase(TripAccess access, CustomerPort customers) {
        this.access = access;
        this.customers = customers;
    }

    public List<Customer> list(String subject) {
        UserProfile profile = access.requireAdmin(subject);
        return customers.findByAccount(profile.accountId());
    }

    public Customer create(String subject, String name, @Nullable String email, @Nullable String phone) {
        UserProfile profile = access.requireAdminWrite(subject);
        return customers.create(profile.accountId(), name, email, phone);
    }

    public Customer update(String subject, UUID customerId, String name,
                           @Nullable String email, @Nullable String phone) {
        UserProfile profile = access.requireAdminWrite(subject);
        return customers.update(profile.accountId(), customerId, name, email, phone)
                .orElseThrow(() -> new TripRejected(TripRejected.Reason.CUSTOMER_NOT_FOUND));
    }

    public void delete(String subject, UUID customerId) {
        UserProfile profile = access.requireAdminWrite(subject);
        if (!customers.delete(profile.accountId(), customerId)) {
            throw new TripRejected(TripRejected.Reason.CUSTOMER_NOT_FOUND);
        }
    }
}
