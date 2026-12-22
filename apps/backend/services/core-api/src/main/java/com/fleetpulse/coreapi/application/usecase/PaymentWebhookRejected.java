package com.fleetpulse.coreapi.application.usecase;

/** Why a payment webhook was rejected; the web adapter answers 400 and changes nothing. */
public class PaymentWebhookRejected extends RuntimeException {

    public enum Reason { INVALID_SIGNATURE, INVALID_EVENT }

    private final Reason reason;

    public PaymentWebhookRejected(Reason reason) {
        this(reason, reason.name());
    }

    public PaymentWebhookRejected(Reason reason, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
    }

    private PaymentWebhookRejected(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
