package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.AddressesApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Address;
import com.fleetpulse.coreapi.adapters.in.web.api.model.FoundPlace;
import com.fleetpulse.coreapi.application.port.out.AddressPort;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

/** The street and the near place of a position (FTW-306), and the places with a name (FTW-342). */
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
                .street(found.street()).nearPlace(found.nearPlace()).area(found.area())
                .city(found.city()).province(found.province()));
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<List<FoundPlace>> searchPlaces(String q) {
        return ResponseEntity.ok(addresses.search(q).stream()
                .map(place -> new FoundPlace(place.name(), place.lat(), place.lon())
                        .street(place.street()).city(place.city()).province(place.province())).toList());
    }
}
