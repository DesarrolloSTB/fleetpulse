package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.domain.account.Checkout;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** FTW-77: GET/PUT subscription endpoints, admin role and read-only account can still pay. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:subscription-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SubscriptionApiTests {

    private static final String PATH = "/api/v1/account/subscription";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private PaymentGateway gateway;

    @BeforeAll
    void createTables() {
        jdbc.sql("""
                CREATE TABLE account (
                    id UUID PRIMARY KEY, name VARCHAR, plan VARCHAR, status VARCHAR,
                    grace_until TIMESTAMP WITH TIME ZONE, gps_vehicles INT, phone_vehicles INT,
                    stripe_customer_id VARCHAR, stripe_subscription_id VARCHAR,
                    last_event_at TIMESTAMP WITH TIME ZONE, open_checkout_session_id VARCHAR
                )
                """).update();
        jdbc.sql("""
                CREATE TABLE user_profile (
                    id UUID PRIMARY KEY, account_id UUID, keycloak_id VARCHAR,
                    email VARCHAR, role VARCHAR, is_main_admin BOOLEAN
                )
                """).update();
        jdbc.sql("CREATE TABLE vehicle (id UUID, account_id UUID, state VARCHAR DEFAULT 'ACTIVE')").update();
        jdbc.sql("CREATE TABLE gps_device (vehicle_id UUID, type VARCHAR)").update();
    }

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        seedAccount("FLEET", "ACTIVE", "admin-a", 2, 8);
        seedAccount("FLEET", "PENDING_PAYMENT", "pending-admin", 2, 8);
        seedAccount("FLEET", "READ_ONLY", "read-only-admin", 2, 8);
        when(gateway.createPortalLink("cus-read-only-admin")).thenReturn("https://billing.stripe.test/portal");
        when(gateway.createCheckout(any()))
                .thenReturn(new Checkout("https://checkout.stripe.test/session/1", "cs_test_1"));
    }

    @Test
    void getReturnsPlanStatusLimitsAndPaidVehicles() throws Exception {
        mvc.perform(get(PATH).with(as("admin-a", "ACCOUNT_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("FLEET"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.maxVehicles").value(25))
                .andExpect(jsonPath("$.historyDays").value(30))
                .andExpect(jsonPath("$.phoneVehicles").value(2))
                .andExpect(jsonPath("$.gpsVehicles").value(8))
                .andExpect(jsonPath("$.checkoutUrl").doesNotExist());
    }

    @Test
    void onlyAccountAdminCanUseTheSubscriptionEndpoints() throws Exception {
        mvc.perform(get(PATH).with(as("driver-a", "DRIVER")))
                .andExpect(status().isForbidden());
        mvc.perform(put(PATH).with(as("driver-a", "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void secondAdminGets403WhileTheMainAdminIsAllowed() throws Exception {
        UUID accountId = jdbc.sql("SELECT account_id FROM user_profile WHERE keycloak_id = 'admin-a'")
                .query(UUID.class).single();
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, email, role, is_main_admin)
                VALUES (?, ?, 'admin-b', 'admin-b@acme.test', 'ACCOUNT_ADMIN', FALSE)
                """).params(UUID.randomUUID(), accountId).update();

        mvc.perform(get(PATH).with(as("admin-b", "ACCOUNT_ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MAIN_ADMIN_REQUIRED"));
        mvc.perform(put(PATH).with(as("admin-b", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MAIN_ADMIN_REQUIRED"));

        mvc.perform(get(PATH).with(as("admin-a", "ACCOUNT_ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void pendingPaymentAccountCanAskForANewCheckoutAndReadOnlyAccountCanPayInThePortal()
            throws Exception {
        mvc.perform(put(PATH).with(as("pending-admin", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.checkoutUrl").value("https://checkout.stripe.test/session/1"));

        mvc.perform(put(PATH).with(as("read-only-admin", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\":\"BUSINESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READ_ONLY"))
                .andExpect(jsonPath("$.plan").value("FLEET"))
                .andExpect(jsonPath("$.checkoutUrl").value("https://billing.stripe.test/portal"));
    }

    @Test
    void upgradeReturnsCheckoutAndLowerPlanThatFitsPaidVehiclesIsRejectedWith409() throws Exception {
        mvc.perform(put(PATH).with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\":\"BUSINESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("FLEET"))
                .andExpect(jsonPath("$.checkoutUrl").isNotEmpty());

        mvc.perform(put(PATH).with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"plan\":\"PERSONAL\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT_REACHED"))
                .andExpect(jsonPath("$.details.maxVehicles").value(3))
                .andExpect(jsonPath("$.details.removeFirst").value(7));
    }

    @Test
    void payingForFewerVehiclesThanRegisteredIsRejectedWith409() throws Exception {
        UUID accountId = jdbc.sql("SELECT account_id FROM user_profile WHERE keycloak_id = 'admin-a'")
                .query(UUID.class).single();
        for (int i = 0; i < 10; i++) {
            jdbc.sql("INSERT INTO vehicle (id, account_id) VALUES (?, ?)")
                    .params(UUID.randomUUID(), accountId).update();
        }

        mvc.perform(put(PATH).with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PERSONAL\",\"phoneVehicles\":1,\"gpsVehicles\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT_REACHED"))
                .andExpect(jsonPath("$.details.registered").value(10))
                .andExpect(jsonPath("$.details.removeFirst").value(9));
    }

    @Test
    void stripeFailureReturns503SoTheAdminCanTryAgain() throws Exception {
        when(gateway.createCheckout(any())).thenThrow(new PaymentGatewayException("Stripe down"));

        mvc.perform(put(PATH).with(as("pending-admin", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PAYMENT_UNAVAILABLE"));
    }

    @Test
    void cancelCallsTheGatewayAndKeepsTheAccountActiveUntilThePeriodEnds() throws Exception {
        mvc.perform(put(PATH).with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cancel\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.checkoutUrl").doesNotExist());

        verify(gateway).cancelAtPeriodEnd("sub-admin-a");
        String status = jdbc.sql("SELECT status FROM account WHERE stripe_subscription_id = 'sub-admin-a'")
                .query(String.class).single();
        assertThat(status).isEqualTo("ACTIVE");
    }

    private void seedAccount(String plan, String status, String subject, int phone, int gps) {
        seedAccount(plan, status, subject, phone, gps, true);
    }

    private void seedAccount(String plan, String status, String subject, int phone, int gps,
                             boolean mainAdmin) {
        UUID accountId = UUID.randomUUID();
        boolean pending = "PENDING_PAYMENT".equals(status);
        jdbc.sql("""
                INSERT INTO account (id, name, plan, status, phone_vehicles, gps_vehicles,
                                     stripe_customer_id, stripe_subscription_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """).params(accountId, "Acme", plan, status, phone, gps,
                pending ? null : "cus-" + subject, pending ? null : "sub-" + subject).update();
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, email, role, is_main_admin)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(UUID.randomUUID(), accountId, subject, subject + "@acme.test",
                "ACCOUNT_ADMIN", mainAdmin).update();
    }

    private static RequestPostProcessor as(String subject, String role) {
        return jwt().jwt(builder -> builder.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
