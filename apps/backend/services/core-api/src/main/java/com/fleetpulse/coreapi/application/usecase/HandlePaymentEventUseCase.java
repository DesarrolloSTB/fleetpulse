package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected.Reason.INVALID_EVENT;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Instant;

/**
 * Handles a signed payment webhook (FTW-77): verifies the signature on the raw body and applies the
 * event to the subscription. The account row is locked and the decision runs on its latest state
 * inside one transaction (review 5), so concurrent events and the daily job cannot overwrite each
 * other. An event type FleetPulse does not use answers 204 and changes nothing (review 6).
 */
public class HandlePaymentEventUseCase {
    private final PaymentGateway gateway;
    private final SubscriptionPort subscriptions;

    public HandlePaymentEventUseCase(PaymentGateway gateway, SubscriptionPort subscriptions) {
        this.gateway = gateway;
        this.subscriptions = subscriptions;
    }

    /** True when the event changed the account, false when it was ignored, repeated or unknown. */
    public boolean handle(String payload, String signatureHeader) {
        PaymentNotification event = gateway.verifyWebhook(payload, signatureHeader).orElse(null);
        if (event == null) {
            return false;
        }
        if (event.type() == PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED
                && (event.plan() == null || event.phoneVehicles() == null || event.gpsVehicles() == null)) {
            throw new PaymentWebhookRejected(INVALID_EVENT);
        }
        return subscriptions.applyEvent(event, current -> decide(event, current));
    }

    private Subscription decide(PaymentNotification event, Subscription current) {
        Instant eventAt = event.createdAt();
        // An event of an older subscription of the same customer must not move this account.
        if (event.type() != PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED
                && event.stripeSubscriptionId() != null && current.stripeSubscriptionId() != null
                && !event.stripeSubscriptionId().equals(current.stripeSubscriptionId())) {
            return current;
        }
        return switch (event.type()) {
            case CHECKOUT_SESSION_COMPLETED -> checkoutCompleted(event, current);
            case INVOICE_PAID -> current.paymentConfirmed(eventAt);
            case INVOICE_PAYMENT_FAILED -> current.paymentFailed(eventAt, eventAt);
            case CUSTOMER_SUBSCRIPTION_DELETED -> current.subscriptionDeleted(eventAt);
        };
    }

    private Subscription checkoutCompleted(PaymentNotification event, Subscription current) {
        Subscription updated = current.checkoutCompleted(event.plan(), event.phoneVehicles(),
                event.gpsVehicles(), event.stripeCustomerId(), event.stripeSubscriptionId(),
                event.createdAt());
        // A difference checkout does not carry a Stripe subscription: sync the items of the
        // existing one so the monthly charge follows the new plan, without charging twice
        // (review 1). A failure here rolls back the transaction, so database and Stripe stay
        // in step and Stripe retries the event.
        boolean differenceCheckout = current.stripeSubscriptionId() != null
                && (event.stripeSubscriptionId() == null
                    || event.stripeSubscriptionId().equals(current.stripeSubscriptionId()));
        if (differenceCheckout && !updated.equals(current)) {
            gateway.updateSubscriptionItems(current.stripeSubscriptionId(), updated.plan(),
                    updated.phoneVehicles(), updated.gpsVehicles());
        }
        return updated;
    }
}