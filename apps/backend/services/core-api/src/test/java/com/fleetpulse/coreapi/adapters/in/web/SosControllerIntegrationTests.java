package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SosControllerIntegrationTests {
    private static final JsonMapper JSON = new JsonMapper();

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Container @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
    }

    @Test
    void sosSendIdempotencyAttendAndReadOnlyAccountFlow() throws Exception {
        // Driver on another vehicle -> 403
        mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA2)
                        .with(as("driver-a", "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":-0.2,\"lon\":-78.5}"))
                .andExpect(status().isForbidden());

        // Admin of Fleet sending -> 403
        mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA1)
                        .with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":-0.2,\"lon\":-78.5}"))
                .andExpect(status().isForbidden());

        // Owner on own vehicle -> 201, duplicate clientId -> 200 and still 1 alert
        UUID clientId = UUID.randomUUID();
        String sosBody = """
                {"clientId":"%s","lat":-0.22,"lon":-78.51,"sentAt":"2026-12-21T17:00:00Z"}
                """.formatted(clientId);
        String created = mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA1)
                        .with(as("owner-a", "VEHICLE_OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sosBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("SOS"))
                .andExpect(jsonPath("$.sentAt").value("2026-12-21T17:00:00Z"))
                .andReturn().getResponse().getContentAsString();
        UUID alertId = UUID.fromString(JSON.readTree(created).get("id").asString());

        mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA1)
                        .with(as("owner-a", "VEHICLE_OWNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sosBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alertId.toString()));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM alert WHERE vehicle_id = ? AND type = 'SOS'")
                .param(fixtures.vehicleA1).query(Integer.class).single()).isEqualTo(1);

        // Driver attending -> 403; Admin attending without note -> 400
        mvc.perform(post("/api/v1/sos/{alertId}/attend", alertId)
                        .with(as("driver-a", "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Checked\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/sos/{alertId}/attend", alertId)
                        .with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTE_REQUIRED"));

        // Account in READ_ONLY can still send and attend SOS
        jdbc.sql("UPDATE account SET status = 'READ_ONLY' WHERE id = ?").param(fixtures.accountA).update();
        mvc.perform(post("/api/v1/sos/{alertId}/attend", alertId)
                        .with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Dispatched help\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value("Dispatched help"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());

        mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA1)
                        .with(as("driver-a", "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":-0.25,\"lon\":-78.52}"))
                .andExpect(status().isCreated());
    }

    @Test
    void personalAdminSetsEmergencyContactAndSendsSos() throws Exception {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();

        mvc.perform(put("/api/v1/account/emergency-contact")
                        .with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ana\",\"phone\":\"+593991112222\",\"email\":\"ana@example.org\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@example.org"));

        mvc.perform(get("/api/v1/account/emergency-contact")
                        .with(as("admin-a", "ACCOUNT_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"));

        mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA2)
                        .with(as("admin-a", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":-0.21,\"lon\":-78.5}"))
                .andExpect(status().isCreated());
        // Placeholder mail adapter is not configured yet, so no unusable share link is created.
        assertThat(jdbc.sql("SELECT COUNT(*) FROM share_link WHERE vehicle_id = ?")
                .param(fixtures.vehicleA2).query(Integer.class).single()).isZero();
    }

    @Test
    void sameClientIdAcrossTwoAccountsCreatesTwoSeparateAlerts() throws Exception {
        UUID sharedClientId = UUID.randomUUID();
        String body = """
                {"clientId":"%s","lat":-0.22,"lon":-78.51}
                """.formatted(sharedClientId);

        String a = mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleA1)
                        .with(as("driver-a", "DRIVER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String b = mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleB1)
                        .with(as("admin-b", "ACCOUNT_ADMIN")) // Fleet admin -> 403; make accountB PERSONAL
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andReturn().getResponse().getContentAsString();

        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountB).update();
        String b2 = mvc.perform(post("/api/v1/vehicles/{id}/sos", fixtures.vehicleB1)
                        .with(as("admin-b", "ACCOUNT_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicleId").value(fixtures.vehicleB1.toString()))
                .andReturn().getResponse().getContentAsString();

        assertThat(JSON.readTree(a).get("id").asString())
                .isNotEqualTo(JSON.readTree(b2).get("id").asString());
        assertThat(b).contains("SOS_NOT_ALLOWED");
    }

    private static RequestPostProcessor as(String subject, String role) {
        return jwt().jwt(builder -> builder.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
