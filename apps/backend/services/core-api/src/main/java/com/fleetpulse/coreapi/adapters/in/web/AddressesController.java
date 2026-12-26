package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.AddressesApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Address;
import com.fleetpulse.coreapi.application.port.out.AddressPort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

/** The street and the near place of a position (FTW-306). */
@RestController
class AddressesController implements AddressesApi {
    private final AddressPort addresses;

    AddressesController(AddressPort addresses) {
        this.addresses = addresses;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Address> getAddress(Double lat, Double lon) {
        var found = addresses.find(lat, lon);
        return ResponseEntity.ok(new Address()
                .street(found.street()).nearPlace(found.nearPlace()).city(found.city()));
    }
}
