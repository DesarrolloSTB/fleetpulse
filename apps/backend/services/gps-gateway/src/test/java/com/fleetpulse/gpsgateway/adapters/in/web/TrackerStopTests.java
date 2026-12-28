package com.fleetpulse.gpsgateway.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.gpsgateway.adapters.out.persistence.JdbcDeviceDirectoryTests;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;

/** The real controller, use case and Redis state, as the phone tracker calls them. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:tracker-stop-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TrackerStopTests {
    private static final String TOKEN = "secret-token";
    private static final String IMEI = JdbcDeviceDirectoryTests.IMEI;
    private static final String STATE_KEY = "vehicle:" + JdbcDeviceDirectoryTests.VEHICLE + ":state";
    private static final String GPS_KEY = "vehicle:" + JdbcDeviceDirectoryTests.VEHICLE + ":gps";
    private static final Instant STOPPED_AT = Instant.parse("2026-12-20T12:00:00Z");

    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7.4.12-alpine").withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", REDIS::getFirstMappedPort);
    }

    @MockitoBean
    private SavePositionPort history;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private StringRedisTemplate redis;

    @AfterAll
    static void stopRedis() {
        REDIS.stop();
    }

    @BeforeAll
    void seedDatabase() throws Exception {
        JdbcDeviceDirectoryTests.seedDevice(jdbc);
        jdbc.sql("""
                INSERT INTO phone_tracker_link (device_id, token_digest)
                SELECT id, ? FROM gps_device WHERE imei = ?
                """).params(sha256(TOKEN), IMEI).update();
    }

    @BeforeEach
    void clearState() {
        redis.delete(List.of(STATE_KEY, GPS_KEY));
    }

    @Test
    void recordsTheStopAndReturns204() throws Exception {
        seedLastSeen(STOPPED_AT.minusSeconds(30));

        postStop(TOKEN, body(STOPPED_AT)).andExpect(status().isNoContent());

        assertThat(state()).containsEntry("stopped_at", STOPPED_AT.toString());
    }

    @Test
    void replayingTheSameStopReturns204() throws Exception {
        seedLastSeen(STOPPED_AT.minusSeconds(30));

        postStop(TOKEN, body(STOPPED_AT)).andExpect(status().isNoContent());
        postStop(TOKEN, body(STOPPED_AT)).andExpect(status().isNoContent());

        assertThat(state()).containsEntry("stopped_at", STOPPED_AT.toString());
    }

    @Test
    void lateStopAfterANewerPositionIsIgnored() throws Exception {
        Instant newerPosition = STOPPED_AT.plusSeconds(10);
        redis.opsForHash().putAll(STATE_KEY, Map.of(
                "lat", "0", "lng", "0", "last_seen", newerPosition.toString()));

        postStop(TOKEN, body(STOPPED_AT)).andExpect(status().isNoContent());

        assertThat(state()).containsEntry("last_seen", newerPosition.toString())
                .doesNotContainKey("stopped_at");
    }

    @Test
    void lateStopAfterANewerStopIsIgnored() throws Exception {
        Instant newerStop = STOPPED_AT.plusSeconds(10);
        seedLastSeen(STOPPED_AT.minusSeconds(30));
        redis.opsForHash().put(STATE_KEY, "stopped_at", newerStop.toString());

        postStop(TOKEN, body(STOPPED_AT)).andExpect(status().isNoContent());

        assertThat(state()).containsEntry("stopped_at", newerStop.toString());
    }

    @Test
    void wrongTokenReturns401AndWritesNothing() throws Exception {
        Instant lastSeen = STOPPED_AT.minusSeconds(30);
        seedLastSeen(lastSeen);

        postStop("wrong-token", body(STOPPED_AT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TRACKER_TOKEN"));

        assertThat(state()).containsEntry("last_seen", lastSeen.toString())
                .doesNotContainKey("stopped_at");
    }

    @Test
    void missingOrInvalidStoppedAtReturns400() throws Exception {
        postStop(TOKEN, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        postStop(TOKEN, "{\"stoppedAt\":\"not-a-date\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"));

        assertThat(state()).isEmpty();
    }

    @Test
    void withNoTheTruckGoesBackToWhereItWasBeforeTheQuestion() throws Exception {
        seedLastSeen(STOPPED_AT);
        redis.opsForHash().putAll(GPS_KEY, Map.of("asked", STOPPED_AT + ",1.5,2.5", "truck", STOPPED_AT + ",9,9"));

        postAboard(TOKEN, "{\"aboard\": false}").andExpect(status().isNoContent());

        assertThat(state()).containsEntry("lat", "1.5").containsEntry("lng", "2.5");
        assertThat(redis.opsForHash().entries(GPS_KEY))
                .containsEntry("aboard", "false").containsEntry("asked", "")
                .containsEntry("truck", STOPPED_AT + ",1.5,2.5");
    }

    @Test
    void anAnswerWithoutAQuestionChangesNothing() throws Exception {
        postAboard(TOKEN, "{\"aboard\": true}").andExpect(status().isNoContent());
        assertThat(redis.hasKey(GPS_KEY)).isFalse();
    }

    @Test
    void anAnswerNeedsAValueAndTheTokenOfThePhone() throws Exception {
        postAboard(TOKEN, "{}").andExpect(status().isBadRequest());
        postAboard("wrong-token", "{\"aboard\": true}").andExpect(status().isUnauthorized());
    }

    private ResultActions postAboard(String token, String body) throws Exception {
        return mvc.perform(post(TrackerController.ABOARD_PATH, IMEI)
                .header("X-Tracker-Token", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions postStop(String token, String body) throws Exception {
        return mvc.perform(post(TrackerController.STOP_PATH, IMEI)
                .header("X-Tracker-Token", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void seedLastSeen(Instant lastSeen) {
        redis.opsForHash().putAll(STATE_KEY, Map.of(
                "lat", "0", "lng", "0", "last_seen", lastSeen.toString()));
    }

    private Map<String, String> state() {
        return redis.<String, String>opsForHash().entries(STATE_KEY);
    }

    private static String body(Instant stoppedAt) {
        return """
                {"stoppedAt": "%s"}
                """.formatted(stoppedAt);
    }

    private static byte[] sha256(String token) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
    }
}
