package com.fleetpulse.coreapi.adapters.out.stripe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.application.usecase.PaymentWebhookRejected;
import com.fleetpulse.coreapi.domain.account.CheckoutRequest;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/** FTW-77: the Stripe adapter refuses live mode, never calls Stripe without a key and checks webhook signatures. */
class StripePaymentGatewayTests {
    private static final String WEBHOOK_SECRET = "whsec_test_secret";

    @Test
    void rejectsLiveModeOrLiveKeys() {
        assertThatThrownBy(() -> new StripePaymentGateway(properties("live", "", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test mode");
        assertThatThrownBy(() -> new StripePaymentGateway(properties("test", "sk_live_123", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test keys");
        assertThat(new StripePaymentGateway(properties("test", "sk_test_123", "whsec_1"))).isNotNull();
    }

    @Test
    void withoutAKeyCheckoutFailsBeforeAnyStripeCall() {
        StripePaymentGateway gateway = new StripePaymentGateway(properties("test", "", ""));
        CheckoutRequest request = new CheckoutRequest(UUID.randomUUID(), null, "a@b.c",
                Plan.FLEET, 0, 10, new BigDecimal("1010"), true);

        assertThatThrownBy(() -> gateway.createCheckout(request))
                .isInstanceOf(PaymentGatewayException.class)
                .hasMessageContaining("STRIPE_SECRET_KEY");
    }

    @Test
    void verifiesTheSignatureOnTheRawBodyAndMapsACheckoutSession() {
        StripePaymentGateway gateway = new StripePaymentGateway(
                properties("test", "", WEBHOOK_SECRET));
        UUID accountId = UUID.randomUUID();
        String payload = checkoutPayload(accountId, "cs_1", 82400);

        PaymentNotification event = gateway.verifyWebhook(payload, sign(payload, WEBHOOK_SECRET)).orElseThrow();

        assertThat(event.eventId()).isEqualTo("evt_checkout_1");
        assertThat(event.type()).isEqualTo(PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED);
        assertThat(event.createdAt()).isEqualTo(Instant.ofEpochSecond(1_766_000_000L));
        assertThat(event.accountId()).isEqualTo(accountId);
        assertThat(event.stripeCustomerId()).isEqualTo("cus_1");
        assertThat(event.stripeSubscriptionId()).isEqualTo("sub_1");
        assertThat(event.plan()).isEqualTo(Plan.FLEET);
        assertThat(event.phoneVehicles()).isEqualTo(2);
        assertThat(event.gpsVehicles()).isEqualTo(8);
        assertThat(event.amount()).isEqualByComparingTo("824");
        assertThat(event.currency()).isEqualTo("USD");
    }

    @Test
    void rejectsMissingWrongOrTamperedSignatures() {
        StripePaymentGateway gateway = new StripePaymentGateway(
                properties("test", "", WEBHOOK_SECRET));
        String payload = checkoutPayload(UUID.randomUUID(), "cs_1", 101000);
        String signature = sign(payload, WEBHOOK_SECRET);

        assertRejected(gateway, payload, null);
        assertRejected(gateway, payload, "t=1,v1=deadbeef");
        assertRejected(gateway, payload + " ", signature);
        assertRejected(gateway, payload, sign(payload, "whsec_other"));
    }

    @Test
    void mapsFailedAndPaidInvoicesAndDeletedSubscriptions() {
        StripePaymentGateway gateway = new StripePaymentGateway(
                properties("test", "", WEBHOOK_SECRET));
        String failed = invoicePayload("evt_failed", "invoice.payment_failed", "cus_1", "sub_1", 11200);
        PaymentNotification failedEvent = gateway.verifyWebhook(failed, sign(failed, WEBHOOK_SECRET)).orElseThrow();
        assertThat(failedEvent.type()).isEqualTo(PaymentNotification.Type.INVOICE_PAYMENT_FAILED);
        assertThat(failedEvent.stripeSubscriptionId()).isEqualTo("sub_1");
        assertThat(failedEvent.stripeCustomerId()).isEqualTo("cus_1");
        assertThat(failedEvent.amount()).isEqualByComparingTo("112");

        String deleted = """
                {"id":"evt_deleted","object":"event","api_version":"2024-06-20",
                 "created":1766000000,"livemode":false,"type":"customer.subscription.deleted",
                 "data":{"object":{"id":"sub_9","object":"subscription","customer":"cus_9"}}}
                """;
        PaymentNotification deletedEvent = gateway.verifyWebhook(deleted, sign(deleted, WEBHOOK_SECRET)).orElseThrow();
        assertThat(deletedEvent.type()).isEqualTo(PaymentNotification.Type.CUSTOMER_SUBSCRIPTION_DELETED);
        assertThat(deletedEvent.stripeSubscriptionId()).isEqualTo("sub_9");
        assertThat(deletedEvent.stripeCustomerId()).isEqualTo("cus_9");
        assertThat(deletedEvent.amount()).isEqualByComparingTo("0");
    }

    @Test
    void anUnpaidCheckoutIsIgnoredSoTheAccountIsNotActivated() {
        // Review 7: only payment_status "paid" activates the account; an unpaid or incomplete
        // checkout.session.completed changes nothing.
        StripePaymentGateway gateway = new StripePaymentGateway(
                properties("test", "", WEBHOOK_SECRET));
        String unpaid = checkoutPayload(UUID.randomUUID(), "cs_unpaid", 82400, "unpaid");
        String noPayment = checkoutPayload(UUID.randomUUID(), "cs_no", 82400, "no_payment_required");

        assertThat(gateway.verifyWebhook(unpaid, sign(unpaid, WEBHOOK_SECRET))).isEmpty();
        assertThat(gateway.verifyWebhook(noPayment, sign(noPayment, WEBHOOK_SECRET))).isEmpty();
    }

    @Test
    void anUnsupportedEventTypeWithAValidSignatureIsIgnored() {
        // Review 6: Stripe sends other types and retries every error; with a valid signature an
        // unused type maps to an empty notification so the webhook answers 204 and changes nothing.
        StripePaymentGateway gateway = new StripePaymentGateway(
                properties("test", "", WEBHOOK_SECRET));
        String payload = """
                {"id":"evt_other","object":"event","created":1766000000,
                 "type":"customer.created","data":{"object":{}}}
                """;

        assertThat(gateway.verifyWebhook(payload, sign(payload, WEBHOOK_SECRET))).isEmpty();
    }

    static String checkoutPayload(UUID accountId, String sessionId, long amountCents) {
        return checkoutPayload(accountId, sessionId, amountCents, "paid");
    }

    static String checkoutPayload(UUID accountId, String sessionId, long amountCents,
                                  String paymentStatus) {
        return """
                {"id":"evt_checkout_1","object":"event","api_version":"2024-06-20",
                 "created":1766000000,"livemode":false,"type":"checkout.session.completed",
                 "data":{"object":{"id":"%s","object":"checkout.session","customer":"cus_1",
                   "subscription":"sub_1","amount_total":%d,"currency":"usd",
                   "payment_status":"%s",
                   "metadata":{"accountId":"%s","plan":"FLEET",
                     "phoneVehicles":"2","gpsVehicles":"8"}}}}
                """.formatted(sessionId, amountCents, paymentStatus, accountId);
    }

    static String invoicePayload(String eventId, String type, String customerId,
                                 String subscriptionId, long amountCents) {
        return """
                {"id":"%s","object":"event","api_version":"2024-06-20",
                 "created":1766000000,"livemode":false,"type":"%s",
                 "data":{"object":{"id":"in_1","object":"invoice","customer":"%s",
                   "subscription":"%s","amount_paid":%d,"amount_due":%d,"currency":"usd"}}}
                """.formatted(eventId, type, customerId, subscriptionId, amountCents, amountCents);
    }

    static String sign(String payload, String secret) {
        try {
            long timestamp = Instant.now().getEpochSecond();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertRejected(StripePaymentGateway gateway, String payload, String signature) {
        assertThatThrownBy(() -> gateway.verifyWebhook(payload, signature))
                .isInstanceOfSatisfying(PaymentWebhookRejected.class,
                        rejected -> assertThat(rejected.reason())
                                .isEqualTo(PaymentWebhookRejected.Reason.INVALID_SIGNATURE));
    }

    private static StripeProperties properties(String mode, String key, String webhookSecret) {
        return new StripeProperties(mode, key, webhookSecret, null, null, null);
    }
}
