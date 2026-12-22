package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.usecase.RequireMainAdminUseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/** Verifies that {@link RequireMainAdminUseCase} rejects a second admin with 403 MAIN_ADMIN_REQUIRED. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:main-admin-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Import(MainAdminAccessTests.SubscriptionGuardProbeController.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MainAdminAccessTests {

    @TestConfiguration
    @RestController
    static class SubscriptionGuardProbeController {
        private final RequireMainAdminUseCase requireMainAdmin;

        SubscriptionGuardProbeController(RequireMainAdminUseCase requireMainAdmin) {
            this.requireMainAdmin = requireMainAdmin;
        }

        @PutMapping("/api/v1/test-main-admin-probe")
        ResponseEntity<Void> probe() {
            requireMainAdmin.require(CurrentUser.subject());
            return ResponseEntity.noContent().build();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;

    @BeforeAll
    void seedDatabase() {
        // The read-only interceptor reads the paid counts of every write, so the probe schema
        // carries them too (FTW-77 merge with FTW-201).
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR, status VARCHAR, phone_vehicles INT, gps_vehicles INT)")
                .update();
        jdbc.sql("""
                CREATE TABLE user_profile (id UUID, account_id UUID, keycloak_id VARCHAR,
                                           role VARCHAR, is_main_admin BOOLEAN)
                """).update();
        UUID accountId = UUID.randomUUID();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 0, 0)").param(accountId).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'main-admin', 'ACCOUNT_ADMIN', TRUE)")
                .param(UUID.randomUUID()).param(accountId).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'second-admin', 'ACCOUNT_ADMIN', FALSE)")
                .param(UUID.randomUUID()).param(accountId).update();
    }

    @Test
    void secondAdminGets403WhileMainAdminIsAllowed() throws Exception {
        when(decoder.decode("main-token")).thenReturn(adminJwt("main-token", "main-admin"));
        when(decoder.decode("second-token")).thenReturn(adminJwt("second-token", "second-admin"));

        mvc.perform(put("/api/v1/test-main-admin-probe").header("Authorization", "Bearer main-token"))
                .andExpect(status().isNoContent());

        mvc.perform(put("/api/v1/test-main-admin-probe").header("Authorization", "Bearer second-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MAIN_ADMIN_REQUIRED"));
    }

    private static Jwt adminJwt(String token, String subject) {
        return Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject(subject)
                .claim("realm_access", Map.of("roles", List.of("ACCOUNT_ADMIN")))
                .build();
    }
}
