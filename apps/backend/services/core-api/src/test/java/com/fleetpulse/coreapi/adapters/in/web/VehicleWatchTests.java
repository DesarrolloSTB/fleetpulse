package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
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

/** FTW-313: PUT and DELETE /api/v1/vehicles/{id}/watch. A-002 has a GT06, A-001 a phone, see {@link VehicleFixtures}. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class VehicleWatchTests {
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

    private VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
    }

    @Test
    void theAdminTurnsItOnAndOff() throws Exception {
        watch(HttpMethod.PUT, "admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA2).andExpect(status().isNoContent());
        String since = since();
        watch(HttpMethod.PUT, "admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA2).andExpect(status().isNoContent());
        assertThat(since()).isNotNull().isEqualTo(since);
        list().andExpect(jsonPath("$[?(@.plate == 'A-002')].watch").value(true))
                .andExpect(jsonPath("$[?(@.plate == 'A-002')].watchSince").exists());

        jdbc.sql("UPDATE vehicle SET watch_armed = TRUE").update();
        watch(HttpMethod.DELETE, "admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA2).andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT watch OR watch_armed OR watch_since IS NOT NULL FROM vehicle WHERE id = ?")
                .param(fixtures.vehicleA2).query(Boolean.class).single()).isFalse();
        list().andExpect(jsonPath("$[?(@.plate == 'A-002')].watchSince").doesNotExist());
    }

    @Test
    void theOwnerWatchesOnlyTheirVehicle() throws Exception {
        watch(HttpMethod.PUT, "owner-a", "VEHICLE_OWNER", fixtures.vehicleA2).andExpect(status().isNotFound());
        jdbc.sql("UPDATE vehicle SET owner_id = ? WHERE id = ?").params(fixtures.ownerA, fixtures.vehicleA2).update();
        watch(HttpMethod.PUT, "owner-a", "VEHICLE_OWNER", fixtures.vehicleA2).andExpect(status().isNoContent());
    }

    @Test
    void nobodyElseCanChangeIt() throws Exception {
        jdbc.sql("UPDATE vehicle SET watch = TRUE, watch_since = NOW(), driver_id = ? WHERE id = ?")
                .params(fixtures.driverA, fixtures.vehicleA2).update();
        String since = since();
        watch(HttpMethod.DELETE, "driver-a", "DRIVER", fixtures.vehicleA2).andExpect(status().isForbidden());
        watch(HttpMethod.DELETE, "admin-b", "ACCOUNT_ADMIN", fixtures.vehicleA2).andExpect(status().isNotFound());
        assertThat(since()).isEqualTo(since);
    }

    @Test
    void aVehicleWithOnlyAPhoneCannotBeWatched() throws Exception {
        watch(HttpMethod.PUT, "admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA1).andExpect(status().isNotFound());
    }

    private String since() {
        return jdbc.sql("SELECT watch_since::text FROM vehicle WHERE id = ?").param(fixtures.vehicleA2)
                .query(String.class).optional().orElse(null);
    }

    private ResultActions list() throws Exception {
        return mvc.perform(get("/api/v1/vehicles").header("Authorization", bearer("admin-a", "ACCOUNT_ADMIN")));
    }

    private ResultActions watch(HttpMethod method, String subject, String role, UUID vehicleId) throws Exception {
        return mvc.perform(request(method, "/api/v1/vehicles/{id}/watch", vehicleId)
                .header("Authorization", bearer(subject, role)));
    }

    private String bearer(String subject, String role) {
        when(decoder.decode(subject)).thenReturn(Jwt.withTokenValue(subject).header("alg", "RS256")
                .subject(subject).claim("realm_access", Map.of("roles", List.of(role))).build());
        return "Bearer " + subject;
    }
}
