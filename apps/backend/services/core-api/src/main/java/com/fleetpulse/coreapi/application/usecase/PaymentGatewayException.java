package com.fleetpulse.coreapi.application.usecase;

/** The payment gateway is not configured or rejected an API call. */
public class PaymentGatewayException extends RuntimeException {

    public PaymentGatewayException(String message) {
        super(message);
    }

    public PaymentGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
