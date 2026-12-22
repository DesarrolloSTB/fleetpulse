package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PaymentGatewayException;
import com.fleetpulse.coreapi.domain.account.Checkout;
import java.util.List;
import java.util.Map;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** FTW-184: POST /api/v1/signup and PENDING_PAYMENT restrictions. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:signup-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SignupControllerTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private IdentityProviderPort identity;
    @MockitoBean
    private PaymentGateway gateway;

    @BeforeAll
    void createTables() {
        jdbc.sql("""
                CREATE TABLE account (
                    id UUID PRIMARY KEY, name VARCHAR, plan VARCHAR, status VARCHAR,
                    gps_vehicles INT, phone_vehicles INT, contact_phone VARCHAR, city VARCHAR,
                    open_checkout_session_id VARCHAR,
                    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
                )
                """).update();
        jdbc.sql("""
                CREATE TABLE user_profile (
                    id UUID PRIMARY KEY, account_id UUID, keycloak_id VARCHAR, role VARCHAR,
                    name VARCHAR, email VARCHAR, phone VARCHAR, is_main_admin BOOLEAN,
                    can_stop_engine BOOLEAN, can_share_links BOOLEAN
                )
                """).update();
    }

    @BeforeEach
    void clearTables() {
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        when(identity.createAdminUser(anyString(), anyString(), anyString())).thenReturn("kc-new-admin");
        when(gateway.createCheckout(any()))
                .thenReturn(new Checkout("https://checkout.stripe.test/session", "cs_test_1"));
    }

    @Test
    void publicSignupCreatesPendingPaymentAccountAndBlocksVehicleWrites() throws Exception {
        String body = """
                {
                  "accountName": "TransAndes",
                  "plan": "FLEET",
                  "adminName": "Ana",
                  "email": "ana@transandes.test",
                  "password": "password123",
                  "gpsVehicles": 2,
                  "phoneVehicles": 1,
                  "contactPhone": "0991234567",
                  "city": "Quito"
                }
                """;

        mvc.perform(post("/api/v1/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").isNotEmpty())
                .andExpect(jsonPath("$.checkoutUrl").value("https://checkout.stripe.test/session"));

        String status = jdbc.sql("SELECT status FROM account").query(String.class).single();
        assertThat(status).isEqualTo("PENDING_PAYMENT");
        Boolean mainAdmin = jdbc.sql("SELECT is_main_admin FROM user_profile WHERE keycloak_id = 'kc-new-admin'")
                .query(Boolean.class).single();
        assertThat(mainAdmin).isTrue();

        when(decoder.decode("ana-token")).thenReturn(Jwt.withTokenValue("ana-token").header("alg", "RS256")
                .subject("kc-new-admin").claim("realm_access", Map.of("roles", List.of("ACCOUNT_ADMIN"))).build());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer ana-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("PENDING_PAYMENT"));

        String vehicleBody = """
                {"plate":"PBA-1234","type":"TRUCK","model":"Hino","device":{"imei":null,"type":"GT06"}}
                """;
        mvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer ana-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_READ_ONLY"));
    }

    @Test
    void stripeFailureKeepsThePendingAccountWithoutCheckoutUrl() throws Exception {
        when(gateway.createCheckout(any())).thenThrow(new PaymentGatewayException("Stripe down"));

        mvc.perform(post("/api/v1/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"accountName":"Acme","plan":"PERSONAL","adminName":"Ana","email":"ana@acme.test",
                         "password":"password123","gpsVehicles":0,"phoneVehicles":1}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").isNotEmpty())
                .andExpect(jsonPath("$.checkoutUrl").doesNotExist());
        assertThat(jdbc.sql("SELECT status FROM account").query(String.class).single())
                .isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        UUID accountId = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status, gps_vehicles, phone_vehicles) VALUES (?, 'A', 'FLEET', 'ACTIVE', 1, 0)")
                .param(accountId).update();
        jdbc.sql("INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email, is_main_admin, can_stop_engine, can_share_links) VALUES (?, ?, 'kc-1', 'ACCOUNT_ADMIN', 'Existing', 'ana@transandes.test', TRUE, FALSE, TRUE)")
                .params(UUID.randomUUID(), accountId).update();

        String body = """
                {
                  "accountName": "TransAndes",
                  "plan": "PERSONAL",
                  "adminName": "Ana",
                  "email": "ana@transandes.test",
                  "password": "password123",
                  "gpsVehicles": 0,
                  "phoneVehicles": 1
                }
                """;

        mvc.perform(post("/api/v1/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }
}
