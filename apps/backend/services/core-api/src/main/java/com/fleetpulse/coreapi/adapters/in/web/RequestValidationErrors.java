package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.application.usecase.MainAdminRequiredException;
import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A missing, too long or unreadable field of a request, or a parameter out of its limits: {@code 400 VALIDATION_ERROR}. */
@RestControllerAdvice
class RequestValidationErrors {

    private static final Logger log = LoggerFactory.getLogger(RequestValidationErrors.class);

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            ConstraintViolationException.class})
    ResponseEntity<ErrorResponse> invalid() {
        return ResponseEntity.badRequest().body(new ErrorResponse("VALIDATION_ERROR", "Check the request fields"));
    }

    @ExceptionHandler(PaymentGatewayException.class)
    ResponseEntity<ErrorResponse> paymentUnavailable(PaymentGatewayException failure) {
        log.warn("Payment gateway failed", failure);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ErrorResponse(
                "PAYMENT_UNAVAILABLE", "Payments are not available now. Try again later"));
    }

    @ExceptionHandler(MainAdminRequiredException.class)
    ResponseEntity<ErrorResponse> mainAdminRequired() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(
                "MAIN_ADMIN_REQUIRED",
                "Only the main account admin can manage the subscription and payments"));
    }
}
