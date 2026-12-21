package com.fleetpulse.coreapi.adapters.out.stripe;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.param.SubscriptionUpdateParams;
import com.stripe.param.checkout.SessionCreateParams;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

/** Stripe adapter using the official Java SDK (FTW-77); test mode only, never live keys. */
@Component
@EnableConfigurationProperties(StripeProperties.class)
class StripePaymentGateway implements PaymentGateway {

    private final StripeProperties properties;

    StripePaymentGateway(StripeProperties properties) {
        validateTestMode(properties);
        this.properties = properties;
    }

    @Override
    public String createCheckout(CheckoutRequest request) {
        SessionCreateParams.Builder params = SessionCreateParams.builder()
                .setMode(request.subscription()
                        ? SessionCreateParams.Mode.SUBSCRIPTION
                        : SessionCreateParams.Mode.PAYMENT)
                .setClientReferenceId(request.accountId().toString())
                .setSuccessUrl(properties.successUrl())
                .setCancelUrl(properties.cancelUrl())
                .putMetadata("accountId", request.accountId().toString())
                .putMetadata("plan", request.plan().name())
                .putMetadata("phoneVehicles", Integer.toString(request.phoneVehicles()))
                .putMetadata("gpsVehicles", Integer.toString(request.gpsVehicles()));
        if (request.customerId() != null && !request.customerId().isBlank()) {
            params.setCustomer(request.customerId());
        } else if (request.customerEmail() != null && !request.customerEmail().isBlank()) {
            params.setCustomerEmail(request.customerEmail());
        }
        if (request.subscription()) {
            addSubscriptionLineItems(params, request.plan(), request.phoneVehicles(), request.gpsVehicles());
        } else {
            params.addLineItem(lineItem("FleetPulse plan change difference", request.amount(), 1L, false));
        }
        try {
            return client().checkout().sessions().create(params.build()).getUrl();
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe checkout failed", e);
        }
    }

    @Override
    public String createPortalLink(String stripeCustomerId) {
        com.stripe.param.billingportal.SessionCreateParams params =
                com.stripe.param.billingportal.SessionCreateParams.builder()
                        .setCustomer(stripeCustomerId)
                        .setReturnUrl(properties.portalReturnUrl())
                        .build();
        try {
            return client().billingPortal().sessions().create(params).getUrl();
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe Customer Portal failed", e);
        }
    }

    @Override
    public void cancelAtPeriodEnd(String stripeSubscriptionId) {
        try {
            client().subscriptions().update(stripeSubscriptionId,
                    SubscriptionUpdateParams.builder().setCancelAtPeriodEnd(true).build());
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe subscription cancel failed", e);
        }
    }

    private static void addSubscriptionLineItems(
            SessionCreateParams.Builder params, Plan plan, int phoneVehicles, int gpsVehicles) {
        if (phoneVehicles > 0) {
            params.addLineItem(lineItem("Phone vehicle plan", plan.phoneMonthlyPrice(), phoneVehicles, true));
        }
        if (gpsVehicles > 0) {
            params.addLineItem(lineItem("GPS vehicle plan", plan.gpsMonthlyPrice(), gpsVehicles, true));
            params.addLineItem(lineItem("GPS device installed", Plan.GPS_DEVICE_PRICE, gpsVehicles, false));
        }
    }

    private static SessionCreateParams.LineItem lineItem(
            String name, BigDecimal dollars, long quantity, boolean monthly) {
        SessionCreateParams.LineItem.PriceData.Builder price =
                SessionCreateParams.LineItem.PriceData.builder()
                        .setCurrency("usd")
                        .setUnitAmount(toCents(dollars))
                        .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                .setName(name)
                                .build());
        if (monthly) {
            price.setRecurring(SessionCreateParams.LineItem.PriceData.Recurring.builder()
                    .setInterval(SessionCreateParams.LineItem.PriceData.Recurring.Interval.MONTH)
                    .build());
        }
        return SessionCreateParams.LineItem.builder()
                .setQuantity(quantity)
                .setPriceData(price.build())
                .build();
    }

    private static long toCents(BigDecimal dollars) {
        return dollars.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }

    private StripeClient client() {
        if (properties.secretKey() == null || properties.secretKey().isBlank()) {
            throw new PaymentGatewayException("STRIPE_SECRET_KEY is not configured");
        }
        return new StripeClient(properties.secretKey());
    }

    private static void validateTestMode(StripeProperties properties) {
        if (!"test".equalsIgnoreCase(properties.mode())) {
            throw new IllegalStateException("Stripe must run in test mode, got mode=" + properties.mode());
        }
        String key = properties.secretKey();
        if (key != null && !key.isBlank() && !key.startsWith("sk_test_") && !key.startsWith("rk_test_")) {
            throw new IllegalStateException("Only Stripe test keys are allowed");
        }
    }
}
