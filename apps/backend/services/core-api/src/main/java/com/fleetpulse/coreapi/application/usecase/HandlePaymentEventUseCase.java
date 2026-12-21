package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected.Reason.INVALID_EVENT;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.PaymentRecord;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Instant;

/**
 * Handles a signed payment webhook (FTW-77): verifies the signature on the raw body, applies the
 * event to the subscription and saves the event id with the account change in one transaction.
 */
public class HandlePaymentEventUseCase {
    private final PaymentGateway gateway;
    private final SubscriptionPort subscriptions;

    public HandlePaymentEventUseCase(PaymentGateway gateway, SubscriptionPort subscriptions) {
        this.gateway = gateway;
        this.subscriptions = subscriptions;
    }

    /** True when the event changed the account, false when it was repeated or unknown. */
    public boolean handle(String payload, String signatureHeader) {
        PaymentNotification event = gateway.verifyWebhook(payload, signatureHeader);
        Subscription current = resolve(event);
        if (current == null) {
            return false;
        }
        Instant eventAt = event.createdAt();
        Subscription updated;
        PaymentRecord.Status status;
        Instant paidAt = null;
        switch (event.type()) {
            case CHECKOUT_SESSION_COMPLETED -> {
                if (event.plan() == null || event.phoneVehicles() == null || event.gpsVehicles() == null) {
                    throw new PaymentWebhookRejected(INVALID_EVENT);
                }
                updated = current.checkoutCompleted(event.plan(), event.phoneVehicles(),
                        event.gpsVehicles(), event.stripeCustomerId(), event.stripeSubscriptionId(), eventAt);
                status = PaymentRecord.Status.PAID;
                paidAt = eventAt;
            }
            case INVOICE_PAID -> {
                updated = current.paymentConfirmed(eventAt);
                status = PaymentRecord.Status.PAID;
                paidAt = eventAt;
            }
            case INVOICE_PAYMENT_FAILED -> {
                updated = current.paymentFailed(eventAt, eventAt);
                status = PaymentRecord.Status.FAILED;
            }
            case CUSTOMER_SUBSCRIPTION_DELETED -> {
                updated = current.subscriptionDeleted(eventAt);
                status = PaymentRecord.Status.PENDING;
            }
            default -> throw new PaymentWebhookRejected(INVALID_EVENT);
        }
        PaymentRecord payment = new PaymentRecord(current.accountId(), event.eventId(),
                event.amount() == null ? java.math.BigDecimal.ZERO : event.amount(),
                event.currency() == null ? "USD" : event.currency(), status, paidAt);
        return subscriptions.applyEvent(payment, updated);
    }

    private Subscription resolve(PaymentNotification event) {
        if (event.accountId() != null) {
            var byId = subscriptions.findById(event.accountId());
            if (byId.isPresent()) {
                return byId.get();
            }
        }
        return subscriptions.findByStripeCustomerOrSubscription(
                event.stripeCustomerId(), event.stripeSubscriptionId()).orElse(null);
    }
}
