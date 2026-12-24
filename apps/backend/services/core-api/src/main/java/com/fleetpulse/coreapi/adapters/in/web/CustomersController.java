package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.CustomersApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Customer;
import com.fleetpulse.coreapi.adapters.in.web.api.model.CustomerInput;
import com.fleetpulse.coreapi.application.usecase.ManageCustomersUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CustomersController implements CustomersApi {
    private final ManageCustomersUseCase customers;

    CustomersController(ManageCustomersUseCase customers) {
        this.customers = customers;
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<List<Customer>> listCustomers() {
        return ResponseEntity.ok(customers.list(CurrentUser.subject()).stream()
                .map(CustomersController::toModel)
                .toList());
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Customer> createCustomer(CustomerInput customerInput) {
        var created = customers.create(CurrentUser.subject(), customerInput.getName(),
                customerInput.getEmail(), customerInput.getPhone());
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(created));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Customer> updateCustomer(UUID customerId, CustomerInput customerInput) {
        var updated = customers.update(CurrentUser.subject(), customerId, customerInput.getName(),
                customerInput.getEmail(), customerInput.getPhone());
        return ResponseEntity.ok(toModel(updated));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> deleteCustomer(UUID customerId) {
        customers.delete(CurrentUser.subject(), customerId);
        return ResponseEntity.noContent().build();
    }

    private static Customer toModel(com.fleetpulse.coreapi.domain.trip.Customer customer) {
        return new Customer(customer.name(), customer.id())
                .email(customer.email())
                .phone(customer.phone());
    }
}
