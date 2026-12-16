package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.VehiclesApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Vehicle;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleInput;
import com.fleetpulse.coreapi.application.usecase.ListVisibleVehiclesUseCase;
import com.fleetpulse.coreapi.application.usecase.RegisterVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/** Vehicles of the contract: list (FTW-43) and register (FTW-116); other operations answer 501. */
@RestController
class VehiclesController implements VehiclesApi {

    private static final Logger log = LoggerFactory.getLogger(VehiclesController.class);

    private final ListVisibleVehiclesUseCase listVisibleVehicles;
    private final RegisterVehicleUseCase registerVehicle;

    VehiclesController(ListVisibleVehiclesUseCase listVisibleVehicles, RegisterVehicleUseCase registerVehicle) {
        this.listVisibleVehicles = listVisibleVehicles;
        this.registerVehicle = registerVehicle;
    }

    @Override
    public ResponseEntity<List<Vehicle>> listVehicles() {
        return ResponseEntity.ok(listVisibleVehicles.execute(CurrentUser.subject()).stream()
                .map(VehicleMapper::toVehicle)
                .toList());
    }

    @Override
    public ResponseEntity<Vehicle> getVehicle(UUID vehicleId) {
        return listVisibleVehicles.findById(CurrentUser.subject(), vehicleId)
                .map(VehicleMapper::toVehicle)
                .map(ResponseEntity::ok)
                .orElseThrow(VehicleNotFoundException::new);
    }

    @Override
    public ResponseEntity<Vehicle> createVehicle(VehicleInput vehicleInput) {
        String subject = CurrentUser.subject();
        var saved = registerVehicle.register(subject, VehicleMapper.toNewVehicle(vehicleInput));
        log.info("Vehicle registered user={} vehicle={}", subject, saved.id());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(VehicleMapper.toVehicle(new VehicleWithLiveState(saved, null)));
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> rejected(VehicleRegistrationRejected rejection, Principal user) {
        log.info("Vehicle rejected user={} reason={}", user.getName(), rejection.reason());
        return switch (rejection.reason()) {
            case NO_ACCOUNT -> error(HttpStatus.FORBIDDEN, rejection, "Your user has no account");
            case DEVICE_NOT_ALLOWED -> error(HttpStatus.BAD_REQUEST, rejection,
                    "Fleet and Business plans need a Coban GPS device");
            case UNKNOWN_USER -> error(HttpStatus.BAD_REQUEST, rejection,
                    "The driver or owner is not a user of this account");
            case PLAN_LIMIT_REACHED -> error(HttpStatus.PAYMENT_REQUIRED, rejection,
                    "The plan has no room for another vehicle; change the plan to add more");
            case PLATE_TAKEN -> error(HttpStatus.CONFLICT, rejection, "The plate is already registered");
            case IMEI_TAKEN -> error(HttpStatus.CONFLICT, rejection, "The IMEI is already registered");
        };
    }

    @ExceptionHandler(VehicleNotFoundException.class)
    ResponseEntity<ErrorResponse> vehicleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("VEHICLE_NOT_FOUND", "Vehicle not found"));
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, VehicleRegistrationRejected rejection,
                                                       String message) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(rejection.reason().name(), message, rejection.details()));
    }

    private static final class VehicleNotFoundException extends RuntimeException {
    }
}
