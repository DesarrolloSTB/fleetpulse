package com.fleetpulse.gpsgateway.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.gpsgateway.adapters.out.persistence.JdbcDeviceDirectoryTests;
import com.fleetpulse.gpsgateway.application.port.out.FindMovementPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishStatusPort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The real controller, use case and JDBC token lookup against H2, as the phone tracker calls them. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:tracker-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TrackerPositionsTests {
    private static final String TOKEN = "secret-token";
    private static final String IMEI = JdbcDeviceDirectoryTests.IMEI;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private FindMovementPort movements;
    @MockitoBean
    private PublishPositionPort positions;
    @MockitoBean
    private PublishStatusPort statuses;
    @MockitoBean
    private SavePositionPort history;
    @MockitoBean
    private RecordStopPort stops;

    @BeforeAll
    void seedDatabase() throws Exception {
        JdbcDeviceDirectoryTests.seedDevice(jdbc);
        jdbc.sql("""
                INSERT INTO phone_tracker_link (device_id, token_digest)
                SELECT id, ? FROM gps_device WHERE imei = ?
                """).params(sha256(TOKEN), IMEI).update();
    }

    @BeforeEach
    void resetMocks() {
        clearInvocations(positions, statuses, history);
    }

    @Test
    void acceptsABatchOfTwoPointsKeepingTheirRecordedTimes() throws Exception {
        Instant first = Instant.now().minusSeconds(30).truncatedTo(ChronoUnit.SECONDS);
        Instant second = first.plusSeconds(10);
        String body = """
                [
                  {"lat": -0.22, "lon": -78.49, "recordedAt": "%s", "speed": 18.5, "heading": 90, "accuracy": 12},
                  {"lat": -0.23, "lon": -78.50, "recordedAt": "%s"}
                ]
                """.formatted(first, second);

        mvc.perform(post(TrackerController.PATH, IMEI)
                        .header("X-Tracker-Token", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isAccepted())
                .andExpect(header().string("X-Tracker-Standby", "false"))
                .andExpect(header().string("X-Tracker-Question", "false"));

        ArgumentCaptor<Position> published = ArgumentCaptor.forClass(Position.class);
        verify(positions, times(2)).publish(any(), published.capture(), any());
        assertThat(published.getAllValues()).extracting(Position::recordedAt).containsExactly(first, second);
        assertThat(published.getAllValues()).extracting(Position::imei).containsOnly(IMEI);
        assertThat(published.getAllValues().get(0).speedKmh()).isEqualTo(18.5);
        assertThat(published.getAllValues()).extracting(Position::accuracy).containsExactly(12.0, null);
        verify(history, times(2)).save(any(), any(), any());
    }

    @Test
    void rejectsABatchWithOneBadPointWithoutPublishing() throws Exception {
        String body = """
                [
                  {"lat": -0.22, "lon": -78.49, "recordedAt": "2026-12-20T12:00:00Z"},
                  {"lat": 95, "lon": -78.50, "recordedAt": "2026-12-20T12:00:10Z"}
                ]
                """;

        mvc.perform(post(TrackerController.PATH, IMEI)
                        .header("X-Tracker-Token", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        verifyNoInteractions(positions, statuses, history);
    }

    @Test
    void publishesTheBatteryOfTheLastPoint() throws Exception {
        sendPoints(80, 14).andExpect(status().isAccepted());
        verify(statuses).publishStatus(any(), eq(new DeviceStatus(null, 14, null)));
    }

    @Test
    void acceptsAnAppThatDoesNotSendTheBatteryAndRejectsAnImpossibleOne() throws Exception {
        sendPoints(null, null).andExpect(status().isAccepted());
        verifyNoInteractions(statuses);
        clearInvocations(positions, history);
        sendPoints(101, 50).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        verifyNoInteractions(positions, statuses, history);
    }

    private ResultActions sendPoints(Integer first, Integer last) throws Exception {
        String point = "{\"lat\": -0.22, \"lon\": -78.49, \"recordedAt\": \"%s\", \"battery\": %s}";
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return mvc.perform(post(TrackerController.PATH, IMEI)
                .header("X-Tracker-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("[" + point.formatted(now.minusSeconds(20), first) + ","
                        + point.formatted(now.minusSeconds(10), last) + "]"));
    }

    @Test
    void rejectsAnEmptyBatchWithoutPublishing() throws Exception {
        mvc.perform(post(TrackerController.PATH, IMEI)
                        .header("X-Tracker-Token", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_POSITION"));
        verifyNoInteractions(positions, statuses, history);
    }

    @Test
    void rejectsMoreThanFiveHundredPointsWithoutPublishing() throws Exception {
        StringBuilder body = new StringBuilder("[");
        for (int i = 0; i < 501; i++) {
            if (i > 0) {
                body.append(',');
            }
            body.append("{\"lat\": 0, \"lon\": 0, \"recordedAt\": \"2026-12-20T12:00:00Z\"}");
        }
        body.append(']');

        mvc.perform(post(TrackerController.PATH, IMEI)
                        .header("X-Tracker-Token", TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(positions, statuses, history);
    }

    @Test
    void rejectsAWrongTokenWithoutPublishing() throws Exception {
        mvc.perform(post(TrackerController.PATH, IMEI)
                        .header("X-Tracker-Token", "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPoint()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TRACKER_TOKEN"));
        verifyNoInteractions(positions, statuses, history);
    }

    @Test
    void rejectsAMissingTokenWithoutPublishing() throws Exception {
        mvc.perform(post(TrackerController.PATH, IMEI)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPoint()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TRACKER_TOKEN"));
        verifyNoInteractions(positions, statuses, history);
    }

    private static String validPoint() {
        String recordedAt = Instant.now().minusSeconds(30).truncatedTo(ChronoUnit.SECONDS).toString();
        return """
                [{"lat": -0.22, "lon": -78.49, "recordedAt": "%s"}]
                """.formatted(recordedAt);
    }

    private static byte[] sha256(String token) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
    }
}
