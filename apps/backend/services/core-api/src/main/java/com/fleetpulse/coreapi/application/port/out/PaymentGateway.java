package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.CheckoutRequest;

/** Hosted payment gateway: Checkout Session, Customer Portal and subscription cancellation (FTW-77). */
public interface PaymentGateway {
    /** Creates a checkout and returns its URL; test mode only. */
    String createCheckout(CheckoutRequest request);

    /** Returns a Customer Portal link so the admin can see payments and the card. */
    String createPortalLink(String stripeCustomerId);

    /** Cancels the Stripe subscription at the end of the paid period. */
    void cancelAtPeriodEnd(String stripeSubscriptionId);
}
