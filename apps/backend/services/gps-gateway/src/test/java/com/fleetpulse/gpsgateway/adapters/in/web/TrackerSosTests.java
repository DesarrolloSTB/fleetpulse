package com.fleetpulse.gpsgateway.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** The SOS of a linked phone, with the real schema (FTW-287). */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class TrackerSosTests {
    private static final String IMEI = "000000000000001";
    private static final String TOKEN = "secret-token";
    private static final UUID CLIENT_ID = UUID.randomUUID();

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of(System.getProperty("fleetpulse.schema-sql"))),
                    "/docker-entrypoint-initdb.d/10-schema.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void seed() throws Exception {
        jdbc.sql("TRUNCATE account CASCADE").update();
        UUID account = UUID.randomUUID();
        UUID vehicle = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'A', 'FLEET', 'ACTIVE')")
                .param(account).update();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, plate, type, model, engine_state, doors_state)
                VALUES (?, ?, 'ABC-1234', 'TRUCK', 'Model', 'OFF', 'LOCKED')
                """).params(vehicle, account).update();
        jdbc.sql("""
                INSERT INTO gps_device (id, vehicle_id, imei, type, installation_status)
                VALUES (?, ?, ?, 'PHONE', 'INSTALLED')
                """).params(device, vehicle, IMEI).update();
        jdbc.sql("INSERT INTO phone_tracker_link (device_id, token_digest) VALUES (?, ?)")
                .params(device, MessageDigest.getInstance("SHA-256")
                        .digest(TOKEN.getBytes(StandardCharsets.US_ASCII))).update();
    }

    @Test
    void savesOneSosWithoutAnAlertWhenThePhoneRetries() throws Exception {
        String body = body("2026-12-25T20:00:05Z",
                ", \"lat\": -0.22, \"lon\": -78.51, \"positionAt\": \"2026-12-25T20:00:00Z\"");

        postSos(TOKEN, body).andExpect(status().isAccepted());
        postSos(TOKEN, body).andExpect(status().isAccepted());

        assertThat(events()).singleElement().satisfies(sos -> assertThat(sos)
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("alert_id", null)
                .containsEntry("source", "APP")
                .containsEntry("lat", "-0.22")
                .containsEntry("at", "2026-12-25T20:00:00Z"));
        assertThat(sentAt()).isEqualTo("2026-12-25T20:00:05Z");
    }

    @Test
    void savesAnSosWithoutPosition() throws Exception {
        postSos(TOKEN, body("2026-12-25T20:00:05Z", "")).andExpect(status().isAccepted());

        assertThat(events()).singleElement().satisfies(sos -> assertThat(sos).containsEntry("position", null));
    }

    @Test
    void aPhoneWithAClockInTheFutureUsesTheTimeOfTheServer() throws Exception {
        postSos(TOKEN, body("2099-01-01T00:00:00Z", "")).andExpect(status().isAccepted());

        assertThat(sentAt()).isBefore(Instant.now().plus(Duration.ofMinutes(1)));
    }

    @Test
    void wrongTokenReturns401AndSavesNothing() throws Exception {
        postSos("wrong-token", body("2026-12-25T20:00:05Z", ""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TRACKER_TOKEN"));

        assertThat(events()).isEmpty();
    }

    @Test
    void badBodyReturns400AndSavesNothing() throws Exception {
        String noId = "{\"sentAt\": \"2026-12-25T20:00:05Z\"}";
        String onlyLat = body("2026-12-25T20:00:05Z", ", \"lat\": -0.22");
        for (String bad : List.of("not json", noId, onlyLat)) {
            postSos(TOKEN, bad).andExpect(status().isBadRequest());
        }

        assertThat(events()).isEmpty();
    }

    private ResultActions postSos(String token, String body) throws Exception {
        return mvc.perform(post(TrackerSosController.PATH, IMEI)
                .header("X-Tracker-Token", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String body(String sentAt, String position) {
        return "{\"clientId\": \"%s\", \"sentAt\": \"%s\"%s}".formatted(CLIENT_ID, sentAt, position);
    }

    private List<Map<String, Object>> events() {
        return jdbc.sql("SELECT *, position->>'lat' AS lat, position->>'at' AS at FROM sos_event")
                .query().listOfRows();
    }

    private Instant sentAt() {
        return jdbc.sql("SELECT sent_at FROM sos_event").query(java.sql.Timestamp.class).single().toInstant();
    }
}
