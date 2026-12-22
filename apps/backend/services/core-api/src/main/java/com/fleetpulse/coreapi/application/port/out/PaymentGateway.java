package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.Checkout;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import java.util.Optional;

/** Hosted payment gateway: Checkout Session, Customer Portal, cancellation and signed webhooks (FTW-77). */
public interface PaymentGateway {
    /** Creates a checkout and returns its URL and session id; test mode only. */
    Checkout createCheckout(CheckoutRequest request);

    /** Returns the URL of a checkout session that is still open; null when it is not open. */
    String openCheckoutUrl(String sessionId);

    /** Returns a Customer Portal link so the admin can see payments and the card. */
    String createPortalLink(String stripeCustomerId);

    /** Closes an open checkout so it can no longer be paid. */
    void expireCheckout(String sessionId);

    /** Cancels now and stops collecting unpaid invoices; an already canceled subscription is fine. */
    void cancelNow(String stripeSubscriptionId);

    /** Cancels the Stripe subscription at the end of the paid period. */
    void cancelAtPeriodEnd(String stripeSubscriptionId);

    /**
     * Updates the items of an existing subscription so the monthly charge follows the new plan and
     * paid counts, without charging twice (FTW-77 review 1): the difference was already paid in
     * Checkout and no proration invoice is created.
     */
    void updateSubscriptionItems(String stripeSubscriptionId, Plan plan, int phoneVehicles, int gpsVehicles);

    /**
     * Verifies the signature on the exact raw body and maps the event; rejects invalid signatures.
     * Empty when the event type is not used by FleetPulse: with a valid signature that answers
     * 204 and changes nothing (FTW-77 review 6).
     */
    Optional<PaymentNotification> verifyWebhook(String payload, String signatureHeader);
}