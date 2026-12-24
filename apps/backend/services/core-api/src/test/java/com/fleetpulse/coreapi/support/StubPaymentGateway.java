package com.fleetpulse.coreapi.support;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected;
import com.fleetpulse.coreapi.domain.account.Checkout;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Test double for Stripe: no network, no keys, records what the use cases ask for. */
public class StubPaymentGateway implements PaymentGateway {

    public final List<CheckoutRequest> checkouts = new ArrayList<>();
    public final List<String> portals = new ArrayList<>();
    public final List<String> expiredSessions = new ArrayList<>();
    public final List<String> canceledSubscriptions = new ArrayList<>();
    public final List<ItemsUpdate> subscriptionUpdates = new ArrayList<>();
    /** Sessions {@link #openCheckoutUrl} reports as still open (FTW-77 review 7). */
    public final Map<String, String> openSessions = new HashMap<>();
    public PaymentNotification webhookEvent;
    public boolean failCancellations;
    private String nextUrl = "https://checkout.stripe.test/session";

    /** What {@link #updateSubscriptionItems} was asked for (FTW-77 review 1). */
    public record ItemsUpdate(String subscriptionId, Plan plan, int phoneVehicles, int gpsVehicles) {
    }

    public void setCheckoutUrl(String url) {
        this.nextUrl = url;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        checkouts.add(request);
        int number = checkouts.size();
        return new Checkout(nextUrl + "/" + number, "cs_test_" + number);
    }

    @Override
    public String openCheckoutUrl(String sessionId) {
        return openSessions.get(sessionId);
    }

    @Override
    public String createPortalLink(String stripeCustomerId) {
        portals.add(stripeCustomerId);
        return "https://billing.stripe.test/portal";
    }

    @Override
    public void expireCheckout(String sessionId) {
        expiredSessions.add(sessionId);
    }

    @Override
    public void cancelAtPeriodEnd(String stripeSubscriptionId) {
        cancelNow(stripeSubscriptionId);
    }

    @Override
    public void cancelNow(String stripeSubscriptionId) {
        if (failCancellations) {
            throw new PaymentGatewayException("Stripe subscription cancel failed");
        }
        canceledSubscriptions.add(stripeSubscriptionId);
    }

    @Override
    public void updateSubscriptionItems(String stripeSubscriptionId, Plan plan,
                                        int phoneVehicles, int gpsVehicles) {
        subscriptionUpdates.add(new ItemsUpdate(stripeSubscriptionId, plan, phoneVehicles, gpsVehicles));
    }

    @Override
    public Optional<PaymentNotification> verifyWebhook(String payload, String signatureHeader) {
        if (webhookEvent == null || signatureHeader == null || signatureHeader.isBlank()) {
            throw new PaymentWebhookRejected(PaymentWebhookRejected.Reason.INVALID_SIGNATURE);
        }
        return Optional.of(webhookEvent);
    }
}