package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.application.usecase.TripRejected;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps TripRejected for the customer, route, trip and zone controllers of the web package. */
@RestControllerAdvice(basePackages = "com.fleetpulse.coreapi.adapters.in.web")
class TripExceptionAdvice {

    @ExceptionHandler(TripRejected.class)
    ResponseEntity<ErrorResponse> rejected(TripRejected rejection) {
        String code = rejection.reason().name();
        HttpStatus status = switch (rejection.reason()) {
            case INVALID_PLACE, INVALID_ROUTE -> HttpStatus.BAD_REQUEST;
            case NO_ACCOUNT, ROLE_NOT_ALLOWED, PLAN_NOT_ALLOWED, ACCOUNT_READ_ONLY,
                 SHARE_LINKS_NOT_ALLOWED -> HttpStatus.FORBIDDEN;
            case CUSTOMER_NOT_FOUND, VEHICLE_NOT_FOUND, ROUTE_NOT_FOUND, TRIP_NOT_FOUND,
                 ZONE_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CUSTOMER_NAME_TAKEN, CUSTOMER_HAS_TRIPS, ROUTE_IN_USE, INVALID_TRIP_STATUS,
                 VEHICLE_HAS_ACTIVE_TRIP, CUSTOMER_WITHOUT_EMAIL, EMAIL_JUST_SENT, ZONE_NAME_TAKEN -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(new ErrorResponse(code, rejection.getMessage()));
    }
}
