package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-77: signed Stripe webhook, idempotency, invalid signatures and public path. */
@SpringBootTest(properties = "fleetpulse.stripe.webhook-secret=whsec_test_secret")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PaymentWebhookTests {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private static final String PATH = "/api/v1/webhooks/payments";
    private static final String SECRET = "whsec_test_secret";
    private static final long CREATED = 1_766_000_000L;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;

    private UUID accountId;

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM payment").update();
        jdbc.sql("DELETE FROM account").update();
        accountId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO account (id, name, plan, status, gps_vehicles, phone_vehicles)
                VALUES (?, 'Andina', 'FLEET', 'PENDING_PAYMENT', 8, 2)
                """).param(accountId).update();
        jdbc.sql("""
                INSERT INTO user_profile (account_id, keycloak_id, role, name, email, is_main_admin)
                VALUES (?, 'admin-a', 'ACCOUNT_ADMIN', 'Ana', 'ana@acme.test', TRUE)
                """).param(accountId).update();
    }

    @Test
    void validCheckoutWebhookActivatesTheAccountAndARepeatedEventDoesNothing() throws Exception {
        String payload = checkoutPayload(accountId, "evt_checkout_1", "cs_1");
        String signature = sign(payload);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("Stripe-Signature", signature))
                .andExpect(status().isNoContent());

        var account = jdbc.sql("""
                SELECT status, plan, phone_vehicles, gps_vehicles, stripe_customer_id,
                       stripe_subscription_id, last_event_at, grace_until
                FROM account WHERE id = ?
                """).param(accountId).query().singleRow();
        assertThat(account.get("status")).isEqualTo("ACTIVE");
        assertThat(account.get("plan")).isEqualTo("FLEET");
        assertThat(account.get("phone_vehicles")).isEqualTo(2);
        assertThat(account.get("gps_vehicles")).isEqualTo(8);
        assertThat(account.get("stripe_customer_id")).isEqualTo("cus_1");
        assertThat(account.get("stripe_subscription_id")).isEqualTo("sub_1");
        assertThat(account.get("last_event_at")).isNotNull();
        assertThat(account.get("grace_until")).isNull();

        var payment = jdbc.sql("SELECT gateway_id, status, amount FROM payment").query().singleRow();
        assertThat(payment.get("gateway_id")).isEqualTo("evt_checkout_1");
        assertThat(payment.get("status")).isEqualTo("PAID");
        assertThat((BigDecimal) payment.get("amount")).isEqualByComparingTo("824.00");

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("Stripe-Signature", signature))
                .andExpect(status().isNoContent());

        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT type FROM outbox_event WHERE account_id = ?").param(accountId)
                .query(String.class).list()).containsExactlyInAnyOrder("GpsOrdered", "GpsOrderReceived");
        assertThat(jdbc.sql("SELECT status FROM account WHERE id = ?").param(accountId)
                .query(String.class).single()).isEqualTo("ACTIVE");
    }

    @Test
    void invalidOrMissingSignatureReturns400AndChangesNothing() throws Exception {
        String payload = checkoutPayload(accountId, "evt_bad_sig", "cs_1");

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("Stripe-Signature", "t=1,v1=deadbeef"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SIGNATURE"));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SIGNATURE"));

        assertThat(jdbc.sql("SELECT status FROM account WHERE id = ?").param(accountId)
                .query(String.class).single()).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isZero();
    }

    @Test
    void invalidCheckoutMetadataReturns400AndChangesNothing() throws Exception {
        String payload = checkoutPayload(accountId, "evt_no_plan", "cs_1")
                .replace("\"plan\":\"FLEET\",", "");

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("Stripe-Signature", sign(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EVENT"));

        assertThat(jdbc.sql("SELECT status FROM account WHERE id = ?").param(accountId)
                .query(String.class).single()).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isZero();
    }

    @Test
    void failedMonthlyPaymentEntersGraceAndPaidInvoiceReturnsToActive() throws Exception {
        activateWithStripeIds();
        String failed = invoicePayload("evt_fail_1", "invoice.payment_failed", CREATED);
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(failed)
                        .header("Stripe-Signature", sign(failed)))
                .andExpect(status().isNoContent());

        var afterFailure = jdbc.sql("""
                SELECT status, grace_until FROM account WHERE id = ?
                """).param(accountId).query().singleRow();
        assertThat(afterFailure.get("status")).isEqualTo("GRACE");
        assertThat(((Timestamp) afterFailure.get("grace_until")).toInstant())
                .isEqualTo(Instant.ofEpochSecond(CREATED).plusSeconds(7 * 24 * 3600L));
        assertThat(jdbc.sql("SELECT status FROM payment WHERE gateway_id = 'evt_fail_1'")
                .query(String.class).single()).isEqualTo("FAILED");

        // Stripe tries the charge again: the admin gets one warning, not one for each try.
        String again = invoicePayload("evt_fail_2", "invoice.payment_failed", CREATED + 1800);
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(again)
                        .header("Stripe-Signature", sign(again)))
                .andExpect(status().isNoContent());
        assertThat(jdbc.sql("""
                SELECT concat_ws(' ', type, data->>'name', data->>'account', data->'recipients'->>0,
                    CAST(data->>'graceUntil' AS timestamptz) = (SELECT grace_until FROM account WHERE id = account_id))
                FROM outbox_event WHERE account_id = ?
                """).param(accountId).query(String.class).list())
                .containsExactly("MonthlyPaymentFailed Ana Andina ana@acme.test t");

        String paid = invoicePayload("evt_paid_1", "invoice.paid", CREATED + 3600);
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(paid)
                        .header("Stripe-Signature", sign(paid)))
                .andExpect(status().isNoContent());

        var afterPayment = jdbc.sql("""
                SELECT status, grace_until FROM account WHERE id = ?
                """).param(accountId).query().singleRow();
        assertThat(afterPayment.get("status")).isEqualTo("ACTIVE");
        assertThat(afterPayment.get("grace_until")).isNull();
        assertThat(jdbc.sql("SELECT status FROM payment WHERE gateway_id = 'evt_paid_1'")
                .query(String.class).single()).isEqualTo("PAID");
    }

    @Test
    void lateEventIsSavedOnceButDoesNotMoveTheAccountBackwards() throws Exception {
        activateWithStripeIds();
        String paid = invoicePayload("evt_paid_new", "invoice.paid", CREATED);
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(paid)
                        .header("Stripe-Signature", sign(paid)))
                .andExpect(status().isNoContent());

        String late = invoicePayload("evt_failed_old", "invoice.payment_failed", CREATED - 60);
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(late)
                        .header("Stripe-Signature", sign(late)))
                .andExpect(status().isNoContent());

        assertThat(jdbc.sql("SELECT status FROM account WHERE id = ?").param(accountId)
                .query(String.class).single()).isEqualTo("ACTIVE");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void bodyOverTheLimitIsRejectedBeforeTheSignatureCheck() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
                        .content(new byte[WebhookRawBodyFilter.MAX_BODY_BYTES + 1])
                        .header("Stripe-Signature", "t=1,v1=deadbeef"))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
    }

    @Test
    void anUnpaidCheckoutAnswers204AndDoesNotActivateTheAccount() throws Exception {
        // Review 7: only a paid checkout activates the account.
        String payload = checkoutPayload(accountId, "evt_unpaid", "cs_unpaid", "unpaid");

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("Stripe-Signature", sign(payload)))
                .andExpect(status().isNoContent());

        assertThat(jdbc.sql("SELECT status FROM account WHERE id = ?").param(accountId)
                .query(String.class).single()).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isZero();
    }

    @Test
    void anUnsupportedEventTypeWithAValidSignatureAnswers204AndChangesNothing() throws Exception {
        String payload = """
                {"id":"evt_other","object":"event","api_version":"2024-06-20",
                 "created":1766000000,"livemode":false,"type":"customer.created",
                 "data":{"object":{}}}
                """;

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(payload)
                        .header("Stripe-Signature", sign(payload)))
                .andExpect(status().isNoContent());

        assertThat(jdbc.sql("SELECT status FROM account WHERE id = ?").param(accountId)
                .query(String.class).single()).isEqualTo("PENDING_PAYMENT");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isZero();
    }

    @Test
    void webhookIsPublicButOtherPaymentPathsStillNeedAToken() throws Exception {
        mvc.perform(post("/api/v1/webhooks/other").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private void activateWithStripeIds() {
        jdbc.sql("""
                UPDATE account SET status = 'ACTIVE', stripe_customer_id = 'cus_1',
                    stripe_subscription_id = 'sub_1' WHERE id = ?
                """).param(accountId).update();
    }

    private static String checkoutPayload(UUID accountId, String eventId, String sessionId) {
        return checkoutPayload(accountId, eventId, sessionId, "paid");
    }

    private static String checkoutPayload(UUID accountId, String eventId, String sessionId,
                                          String paymentStatus) {
        return """
                {"id":"%s","object":"event","api_version":"2024-06-20",
                 "created":%d,"livemode":false,"type":"checkout.session.completed",
                 "data":{"object":{"id":"%s","object":"checkout.session","customer":"cus_1",
                   "subscription":"sub_1","amount_total":82400,"currency":"usd",
                   "payment_status":"%s",
                   "metadata":{"accountId":"%s","plan":"FLEET",
                     "phoneVehicles":"2","gpsVehicles":"8"}}}}
                """.formatted(eventId, CREATED, sessionId, paymentStatus, accountId);
    }

    private static String invoicePayload(String eventId, String type, long created) {
        return """
                {"id":"%s","object":"event","api_version":"2024-06-20",
                 "created":%d,"livemode":false,"type":"%s",
                 "data":{"object":{"id":"in_1","object":"invoice","customer":"cus_1",
                   "subscription":"sub_1","amount_paid":11200,"amount_due":11200,"currency":"usd"}}}
                """.formatted(eventId, created, type);
    }

    private static String sign(String payload) {
        try {
            long timestamp = Instant.now().getEpochSecond();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
