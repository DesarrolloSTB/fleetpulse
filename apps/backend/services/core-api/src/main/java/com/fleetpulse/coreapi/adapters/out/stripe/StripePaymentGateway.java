package com.fleetpulse.coreapi.adapters.out.stripe;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected;
import com.fleetpulse.coreapi.application.usecase.SubscriptionRejected;
import com.fleetpulse.coreapi.domain.account.Checkout;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.net.Webhook;
import com.stripe.param.PriceCreateParams;
import com.stripe.param.SubscriptionUpdateParams;
import com.stripe.param.checkout.SessionCreateParams;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Stripe adapter using the official Java SDK (FTW-77); test mode only, never live keys. */
@Component
@EnableConfigurationProperties(StripeProperties.class)
class StripePaymentGateway implements PaymentGateway {

    private static final JsonMapper JSON = new JsonMapper();
    private final StripeProperties properties;

    StripePaymentGateway(StripeProperties properties) {
        validateTestMode(properties);
        this.properties = properties;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        SessionCreateParams.Builder params = SessionCreateParams.builder()
                .setMode(request.subscription()
                        ? SessionCreateParams.Mode.SUBSCRIPTION
                        : SessionCreateParams.Mode.PAYMENT)
                // Cards confirm at once, so a completed session is always paid.
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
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
            addSubscriptionLineItems(params, request);
        } else {
            params.addLineItem(lineItem("FleetPulse plan change difference", request.amount(), 1L, false));
        }
        try {
            com.stripe.model.checkout.Session session = client().checkout().sessions().create(params.build());
            return new Checkout(session.getUrl(), session.getId());
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe checkout failed", e);
        }
    }

    @Override
    public String openCheckoutUrl(String sessionId) {
        try {
            com.stripe.model.checkout.Session session = client().checkout().sessions().retrieve(sessionId);
            if ("complete".equals(session.getStatus())) {
                // Paid, but its webhook has not arrived: another checkout would charge twice.
                throw new SubscriptionRejected(SubscriptionRejected.Reason.PAYMENT_IN_PROGRESS);
            }
            return "open".equals(session.getStatus()) ? session.getUrl() : null;
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe checkout lookup failed", e);
        }
    }

    @Override
    public void expireCheckout(String sessionId) {
        try {
            client().checkout().sessions().expire(sessionId);
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe checkout expire failed", e);
        }
    }

    @Override
    public void cancelNow(String stripeSubscriptionId) {
        try {
            client().subscriptions().cancel(stripeSubscriptionId);
        } catch (StripeException e) {
            if (!"resource_missing".equals(e.getCode())) {
                throw new PaymentGatewayException("Stripe subscription cancel failed", e);
            }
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

    @Override
    public void updateSubscriptionItems(String stripeSubscriptionId, Plan plan,
                                        int phoneVehicles, int gpsVehicles) {
        try {
            StripeClient client = client();
            com.stripe.model.Subscription subscription =
                    client.subscriptions().retrieve(stripeSubscriptionId);
            // One request replaces every item: Stripe refuses a subscription without items, and a
            // failure half way would leave a wrong monthly charge. Never prorated: the difference
            // was already paid in Checkout.
            // It also drops a pending cancellation: who pays for a new plan wants to keep the account.
            SubscriptionUpdateParams.Builder params = SubscriptionUpdateParams.builder()
                    .setCancelAtPeriodEnd(false)
                    .setProrationBehavior(SubscriptionUpdateParams.ProrationBehavior.NONE);
            for (com.stripe.model.SubscriptionItem item : subscription.getItems().getData()) {
                params.addItem(SubscriptionUpdateParams.Item.builder()
                        .setId(item.getId()).setDeleted(true).build());
            }
            if (phoneVehicles > 0) {
                params.addItem(SubscriptionUpdateParams.Item.builder()
                        .setPrice(recurringPrice(client, "FleetPulse phone vehicle", plan.phoneMonthlyPrice()))
                        .setQuantity((long) phoneVehicles)
                        .build());
            }
            if (gpsVehicles > 0) {
                params.addItem(SubscriptionUpdateParams.Item.builder()
                        .setPrice(recurringPrice(client, "FleetPulse GPS vehicle", plan.gpsMonthlyPrice()))
                        .setQuantity((long) gpsVehicles)
                        .build());
            }
            client.subscriptions().update(stripeSubscriptionId, params.build());
        } catch (StripeException e) {
            throw new PaymentGatewayException("Stripe subscription update failed", e);
        }
    }

    private static String recurringPrice(StripeClient client, String name, BigDecimal dollars)
            throws StripeException {
        return client.prices().create(PriceCreateParams.builder()
                .setCurrency("usd")
                .setUnitAmount(toCents(dollars))
                .setRecurring(PriceCreateParams.Recurring.builder()
                        .setInterval(PriceCreateParams.Recurring.Interval.MONTH)
                        .build())
                .setProductData(PriceCreateParams.ProductData.builder().setName(name).build())
                .build()).getId();
    }

    @Override
    public Optional<PaymentNotification> verifyWebhook(String payload, String signatureHeader) {
        String secret = properties.webhookSecret();
        if (secret == null || secret.isBlank() || signatureHeader == null || signatureHeader.isBlank()) {
            throw new PaymentWebhookRejected(PaymentWebhookRejected.Reason.INVALID_SIGNATURE);
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signatureHeader, secret);
        } catch (SignatureVerificationException | RuntimeException e) {
            throw new PaymentWebhookRejected(PaymentWebhookRejected.Reason.INVALID_SIGNATURE, e);
        }
        try {
            // An event type FleetPulse does not use maps to null: the webhook answers 204 and
            // changes nothing instead of making Stripe retry a 400 forever (FTW-77 review 6).
            return Optional.ofNullable(toNotification(event));
        } catch (RuntimeException e) {
            throw new PaymentWebhookRejected(PaymentWebhookRejected.Reason.INVALID_EVENT, e);
        }
    }

    private static PaymentNotification toNotification(Event event) {
        PaymentNotification.Type type = switch (event.getType()) {
            case "checkout.session.completed" -> PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED;
            case "invoice.paid" -> PaymentNotification.Type.INVOICE_PAID;
            case "invoice.payment_failed" -> PaymentNotification.Type.INVOICE_PAYMENT_FAILED;
            case "customer.subscription.deleted" -> PaymentNotification.Type.CUSTOMER_SUBSCRIPTION_DELETED;
            default -> null;
        };
        if (type == null) {
            return null;
        }
        String rawJson = event.getDataObjectDeserializer().getRawJson();
        JsonNode object = rawJson == null || rawJson.isBlank()
                ? JSON.createObjectNode() : JSON.readTree(rawJson);
        // Review 7: activate only when the checkout was actually paid; an unpaid
        // checkout.session.completed is ignored like an unused event type.
        if (type == PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED
                && !"paid".equals(string(object, "payment_status"))) {
            return null;
        }
        // The first invoice belongs to the checkout, which already records that payment.
        if ("subscription_create".equals(string(object, "billing_reason"))) {
            return null;
        }
        Instant createdAt = event.getCreated() == null
                ? Instant.now() : Instant.ofEpochSecond(event.getCreated());
        String customerId = idOf(object.get("customer"));
        String subscriptionId = type == PaymentNotification.Type.CUSTOMER_SUBSCRIPTION_DELETED
                ? string(object, "id") : subscriptionOf(object);
        UUID accountId = null;
        Plan plan = null;
        Integer phoneVehicles = null;
        Integer gpsVehicles = null;
        if (type == PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED) {
            JsonNode metadata = object.has("metadata") && object.get("metadata").isObject()
                    ? object.get("metadata") : JSON.createObjectNode();
            String accountRef = string(metadata, "accountId");
            if (accountRef == null) {
                accountRef = string(object, "client_reference_id");
            }
            if (accountRef != null) {
                accountId = UUID.fromString(accountRef);
            }
            String planName = string(metadata, "plan");
            if (planName != null) {
                plan = Plan.valueOf(planName.toUpperCase(Locale.ROOT));
            }
            phoneVehicles = integer(metadata, "phoneVehicles");
            gpsVehicles = integer(metadata, "gpsVehicles");
        }
        long cents = switch (type) {
            case CHECKOUT_SESSION_COMPLETED -> number(object, "amount_total");
            case INVOICE_PAID -> firstNumber(object, "amount_paid", "amount_due");
            case INVOICE_PAYMENT_FAILED -> firstNumber(object, "amount_due", "amount_paid");
            case CUSTOMER_SUBSCRIPTION_DELETED -> 0L;
        };
        String currency = string(object, "currency");
        currency = currency == null || currency.isBlank() ? "USD" : currency.toUpperCase(Locale.ROOT);
        return new PaymentNotification(event.getId(), type, createdAt, accountId, customerId,
                subscriptionId, plan, phoneVehicles, gpsVehicles,
                BigDecimal.valueOf(cents).movePointLeft(2), currency);
    }

    private static String subscriptionOf(JsonNode object) {
        String subscription = idOf(object.get("subscription"));
        if (subscription == null && object.has("parent") && object.get("parent").isObject()) {
            JsonNode parent = object.get("parent");
            if (parent.has("subscription_details") && parent.get("subscription_details").isObject()) {
                subscription = idOf(parent.get("subscription_details").get("subscription"));
            }
        }
        return subscription;
    }

    private static String idOf(JsonNode element) {
        if (element == null || element.isNull()) {
            return null;
        }
        if (element.isObject()) {
            return string(element, "id");
        }
        return element.asString();
    }

    private static String string(JsonNode object, String key) {
        JsonNode element = object.get(key);
        return element == null || element.isNull() ? null : element.asString();
    }

    private static Integer integer(JsonNode object, String key) {
        JsonNode element = object.get(key);
        return element == null || element.isNull() ? null : Integer.valueOf(element.asString());
    }

    private static long number(JsonNode object, String key) {
        JsonNode element = object.get(key);
        return element == null || element.isNull() ? 0L : element.asLong();
    }

    private static long firstNumber(JsonNode object, String first, String second) {
        long value = number(object, first);
        return value != 0L ? value : number(object, second);
    }

    private static void addSubscriptionLineItems(
            SessionCreateParams.Builder params, CheckoutRequest request) {
        Plan plan = request.plan();
        int phoneVehicles = request.phoneVehicles();
        int gpsVehicles = request.gpsVehicles();
        if (phoneVehicles > 0) {
            params.addLineItem(lineItem("Phone vehicle plan", plan.phoneMonthlyPrice(), phoneVehicles, true));
        }
        if (gpsVehicles > 0) {
            params.addLineItem(lineItem("GPS vehicle plan", plan.gpsMonthlyPrice(), gpsVehicles, true));
        }
        if (request.newGpsDevices() > 0) {
            params.addLineItem(lineItem("GPS device installed", Plan.GPS_DEVICE_PRICE, request.newGpsDevices(), false));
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

    /** Package-private so a test can point it at a local server. */
    StripeClient client() {
        if (properties.secretKey() == null || properties.secretKey().isBlank()) {
            throw new PaymentGatewayException("STRIPE_SECRET_KEY is not configured");
        }
        return StripeClient.builder()
                .setApiKey(properties.secretKey())
                .setConnectTimeout(2_000)
                .setReadTimeout(20_000)
                .build();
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
