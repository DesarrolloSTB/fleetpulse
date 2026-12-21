package com.fleetpulse.coreapi.support;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Test double for Stripe: no network, no keys, records what the use cases ask for. */
public class StubPaymentGateway implements PaymentGateway {

    public final List<CheckoutRequest> checkouts = new ArrayList<>();
    public final List<String> portals = new ArrayList<>();
    public final List<String> canceledSubscriptions = new ArrayList<>();
    public PaymentNotification webhookEvent;
    private String nextUrl = "https://checkout.stripe.test/session";

    public void setCheckoutUrl(String url) {
        this.nextUrl = url;
    }

    @Override
    public String createCheckout(CheckoutRequest request) {
        checkouts.add(request);
        return nextUrl + "/" + checkouts.size();
    }

    @Override
    public String createPortalLink(String stripeCustomerId) {
        portals.add(stripeCustomerId);
        return "https://billing.stripe.test/portal";
    }

    @Override
    public void cancelAtPeriodEnd(String stripeSubscriptionId) {
        canceledSubscriptions.add(stripeSubscriptionId);
    }

    @Override
    public Optional<PaymentNotification> verifyWebhook(String payload, String signatureHeader) {
        if (webhookEvent == null || signatureHeader == null || signatureHeader.isBlank()) {
            throw new PaymentWebhookRejected(PaymentWebhookRejected.Reason.INVALID_SIGNATURE);
        }
        return Optional.of(webhookEvent);
    }
}