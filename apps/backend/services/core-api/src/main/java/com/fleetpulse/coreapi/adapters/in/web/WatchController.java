package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.WatchApi;
import com.fleetpulse.coreapi.application.usecase.WatchVehicleUseCase;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Watch of a parked vehicle (FTW-313). */
@RestController
class WatchController implements WatchApi {
    private static final Logger log = LoggerFactory.getLogger(WatchController.class);

    private final WatchVehicleUseCase watch;

    WatchController(WatchVehicleUseCase watch) {
        this.watch = watch;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER')")
    public ResponseEntity<Void> watchVehicle(UUID vehicleId) {
        return turn(vehicleId, true);
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER')")
    public ResponseEntity<Void> unwatchVehicle(UUID vehicleId) {
        return turn(vehicleId, false);
    }

    private ResponseEntity<Void> turn(UUID vehicleId, boolean on) {
        String subject = CurrentUser.subject();
        if (!watch.execute(subject, vehicleId, on)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle not found, or it has no GPS");
        }
        log.info("Watch {} user={} vehicle={}", on ? "on" : "off", subject, vehicleId);
        return ResponseEntity.noContent().build();
    }
}
