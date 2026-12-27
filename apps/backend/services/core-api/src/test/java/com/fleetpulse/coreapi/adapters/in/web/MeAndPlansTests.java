package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:me-and-plans-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MeAndPlansTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    private UUID accountId;

    @BeforeAll
    void seedDatabase() {
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR, status VARCHAR, name VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE user_profile (id UUID, account_id UUID, keycloak_id VARCHAR,
                                           role VARCHAR, name VARCHAR, can_share_links BOOLEAN,
                                           can_add_trips BOOLEAN, can_share_customer BOOLEAN DEFAULT FALSE,
                                           also_drives BOOLEAN DEFAULT FALSE)
                """).update();
        accountId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 'Transportes Andinos')").param(accountId).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'driver-sub', 'DRIVER', 'Carlos', FALSE, FALSE, TRUE, FALSE)")
                .param(userId).param(accountId).update();
    }

    @Test
    void returnsAuthenticatedUserProfile() throws Exception {
        when(decoder.decode("driver-token")).thenReturn(Jwt.withTokenValue("driver-token")
                .header("alg", "RS256").subject("driver-sub")
                .claim("realm_access", Map.of("roles", List.of("DRIVER"))).build());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer driver-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").isNotEmpty())
                .andExpect(jsonPath("$.accountId").value(accountId.toString()))
                .andExpect(jsonPath("$.name").value("Carlos"))
                .andExpect(jsonPath("$.accountName").value("Transportes Andinos"))
                .andExpect(jsonPath("$.role").value("DRIVER"))
                .andExpect(jsonPath("$.plan").value("FLEET"))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.canShareLinks").value(false))
                .andExpect(jsonPath("$.canShareCustomer").value(true))
                .andExpect(jsonPath("$.alsoDrives").value(false));
    }

    @Test
    void returns404WhenUserProfileDoesNotExist() throws Exception {
        when(decoder.decode("unknown-token")).thenReturn(Jwt.withTokenValue("unknown-token")
                .header("alg", "RS256").subject("unknown-sub")
                .claim("realm_access", Map.of("roles", List.of("DRIVER"))).build());

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer unknown-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    @Test
    void returnsPublicPlansWithoutToken() throws Exception {
        mvc.perform(get("/api/v1/plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].code").value("PERSONAL"))
                .andExpect(jsonPath("$[0].phoneMonthlyPrice").value(4))
                .andExpect(jsonPath("$[0].gpsMonthlyPrice").value(8))
                .andExpect(jsonPath("$[0].maxVehicles").value(3))
                .andExpect(jsonPath("$[0].historyDays").value(7))
                .andExpect(jsonPath("$[1].code").value("FLEET"))
                .andExpect(jsonPath("$[1].phoneMonthlyPrice").value(8))
                .andExpect(jsonPath("$[1].gpsMonthlyPrice").value(12))
                .andExpect(jsonPath("$[1].maxVehicles").value(25))
                .andExpect(jsonPath("$[1].historyDays").value(30))
                .andExpect(jsonPath("$[2].code").value("BUSINESS"))
                .andExpect(jsonPath("$[2].phoneMonthlyPrice").value(11))
                .andExpect(jsonPath("$[2].gpsMonthlyPrice").value(15))
                .andExpect(jsonPath("$[2].maxVehicles").value(100))
                .andExpect(jsonPath("$[2].historyDays").value(90));
    }
}
