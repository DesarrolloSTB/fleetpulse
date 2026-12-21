package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import java.util.Optional;

/** Hosted payment gateway: Checkout Session, Customer Portal, cancellation and signed webhooks (FTW-77). */
public interface PaymentGateway {
    /** Creates a checkout and returns its URL; test mode only. */
    String createCheckout(CheckoutRequest request);

    /** Returns a Customer Portal link so the admin can see payments and the card. */
    String createPortalLink(String stripeCustomerId);

    /** Cancels the Stripe subscription at the end of the paid period. */
    void cancelAtPeriodEnd(String stripeSubscriptionId);

    /**
     * Verifies the signature on the exact raw body and maps the event; rejects invalid signatures.
     * Empty when the event type is not used by FleetPulse: with a valid signature that answers
     * 204 and changes nothing (FTW-77 review 6).
     */
    Optional<PaymentNotification> verifyWebhook(String payload, String signatureHeader);
}