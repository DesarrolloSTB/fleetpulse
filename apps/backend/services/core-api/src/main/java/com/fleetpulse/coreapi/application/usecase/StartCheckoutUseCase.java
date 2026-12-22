package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.Checkout;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** Starts a Stripe Checkout Session for a new account or for the difference of a change (FTW-77). */
public class StartCheckoutUseCase {
    private final PaymentGateway gateway;
    private final SubscriptionPort subscriptions;

    public StartCheckoutUseCase(PaymentGateway gateway, SubscriptionPort subscriptions) {
        this.gateway = gateway;
        this.subscriptions = subscriptions;
    }

    /** First month of a PENDING_PAYMENT account: monthly plan plus the one-time GPS devices. */
    public String forSignup(UUID accountId, String email, Plan plan, int phoneVehicles, int gpsVehicles) {
        return open(new CheckoutRequest(accountId, null, email, plan, phoneVehicles, gpsVehicles, gpsVehicles,
                plan.firstMonthPrice(phoneVehicles, gpsVehicles), true), true);
    }

    /** One-time payment of the difference when a plan or the paid vehicle count goes up. */
    public String forChange(UUID accountId, String stripeCustomerId, Plan plan,
                            int phoneVehicles, int gpsVehicles, BigDecimal difference) {
        return open(new CheckoutRequest(accountId, stripeCustomerId, null, plan,
                phoneVehicles, gpsVehicles, 0, difference, false), false);
    }

    /**
     * Subscription checkout for an account from before Stripe: it has no subscription to pay a
     * difference on. Only the added GPS devices are charged; it already owns the others.
     */
    public String forSubscription(UUID accountId, String customerId, String email, Plan plan,
                                  int phoneVehicles, int gpsVehicles, int newGpsDevices) {
        BigDecimal amount = plan.monthlyPrice(phoneVehicles, gpsVehicles)
                .add(Plan.GPS_DEVICE_PRICE.multiply(BigDecimal.valueOf(newGpsDevices)));
        return open(new CheckoutRequest(accountId, customerId, email, plan,
                phoneVehicles, gpsVehicles, newGpsDevices, amount, true), false);
    }

    /** Closes the open checkout of the account: its price was for the plan the account had then. */
    public void expireOpen(UUID accountId) {
        subscriptions.findOpenCheckoutSession(accountId)
                .filter(session -> gateway.openCheckoutUrl(session) != null)
                .ifPresent(gateway::expireCheckout);
    }

    /**
     * An account has one payable checkout at a time, or two could be paid: the open one is reused
     * when it asks for the same, and expired when the request changed.
     * shortcut: two requests at the same instant can still open two; add a Stripe idempotency key
     * if that ever happens.
     */
    private String open(CheckoutRequest request, boolean reuse) {
        if (reuse) {
            Optional<String> url = subscriptions.findOpenCheckoutSession(request.accountId())
                    .map(gateway::openCheckoutUrl);
            if (url.isPresent()) {
                return url.get();
            }
        } else {
            expireOpen(request.accountId());
        }
        Checkout checkout = gateway.createCheckout(request);
        subscriptions.saveOpenCheckoutSession(request.accountId(), checkout.sessionId());
        return checkout.url();
    }
}
