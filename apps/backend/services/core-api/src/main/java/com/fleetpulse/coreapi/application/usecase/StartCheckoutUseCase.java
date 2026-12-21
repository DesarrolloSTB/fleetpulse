package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.math.BigDecimal;
import java.util.UUID;

/** Starts a Stripe Checkout Session for a new account or for the difference of a change (FTW-77). */
public class StartCheckoutUseCase {
    private final PaymentGateway gateway;

    public StartCheckoutUseCase(PaymentGateway gateway) {
        this.gateway = gateway;
    }

    /** First month of a PENDING_PAYMENT account: monthly plan plus the one-time GPS devices. */
    public String forSignup(UUID accountId, String email, Plan plan, int phoneVehicles, int gpsVehicles) {
        return gateway.createCheckout(new CheckoutRequest(accountId, null, email, plan,
                phoneVehicles, gpsVehicles, plan.firstMonthPrice(phoneVehicles, gpsVehicles), true));
    }

    /** One-time payment of the difference when a plan or the paid vehicle count goes up. */
    public String forChange(UUID accountId, String stripeCustomerId, Plan plan,
                            int phoneVehicles, int gpsVehicles, BigDecimal difference) {
        return gateway.createCheckout(new CheckoutRequest(accountId, stripeCustomerId, null, plan,
                phoneVehicles, gpsVehicles, difference, false));
    }

    /**
     * Subscription checkout for an account that has no Stripe subscription yet (an account from
     * before Stripe, FTW-77 review 4): it must pay a subscription, not a one-time difference.
     */
    public String forSubscription(UUID accountId, String customerId, String email, Plan plan,
                                  int phoneVehicles, int gpsVehicles) {
        return gateway.createCheckout(new CheckoutRequest(accountId, customerId, email, plan,
                phoneVehicles, gpsVehicles, plan.firstMonthPrice(phoneVehicles, gpsVehicles), true));
    }
}
