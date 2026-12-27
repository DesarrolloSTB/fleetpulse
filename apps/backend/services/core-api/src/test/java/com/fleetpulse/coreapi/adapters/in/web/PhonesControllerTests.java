package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-120: PUT /api/v1/me/phones/{phoneId}. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PhonesControllerTests {
    private static final String PHONE = "cAbCdEfGhIjKlMnOpQr-_1";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = FleetPulseContainers.mongo();

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void seed() {
        VehicleFixtures.seed(jdbc);
    }

    @Test
    void thePhoneIsOfTheLastUserThatEntered() throws Exception {
        register(PHONE, "admin-a", "ACCOUNT_ADMIN").andExpect(status().isNoContent());
        register(PHONE, "owner-a", "VEHICLE_OWNER").andExpect(status().isNoContent());

        assertThat(jdbc.sql("SELECT u.keycloak_id FROM sos_phone p JOIN user_profile u ON u.id = p.user_id WHERE p.id = ?")
                .param(PHONE).query(String.class).list()).containsExactly("owner-a");
    }

    @Test
    void aDriverOrAWrongIdIsRefused() throws Exception {
        register(PHONE, "driver-a", "DRIVER").andExpect(status().isForbidden());
        register("not-a-phone", "admin-a", "ACCOUNT_ADMIN").andExpect(status().isBadRequest());

        assertThat(jdbc.sql("SELECT COUNT(*) FROM sos_phone").query(Integer.class).single()).isZero();
    }

    private ResultActions register(String phone, String subject, String role) throws Exception {
        when(decoder.decode(subject)).thenReturn(Jwt.withTokenValue(subject).header("alg", "RS256")
                .subject(subject).claim("realm_access", Map.of("roles", List.of(role))).build());
        return mvc.perform(put("/api/v1/me/phones/{id}", phone).header("Authorization", "Bearer " + subject));
    }
}
