package com.fleetpulse.coreapi.adapters.out.stripe;

import com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.net.Webhook;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class StripeWebhookReader {

    private static final JsonMapper JSON = new JsonMapper();
    private final StripeProperties properties;

    StripeWebhookReader(StripeProperties properties) {
        this.properties = properties;
    }

    Optional<PaymentNotification> verifyWebhook(String payload, String signatureHeader) {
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
}
