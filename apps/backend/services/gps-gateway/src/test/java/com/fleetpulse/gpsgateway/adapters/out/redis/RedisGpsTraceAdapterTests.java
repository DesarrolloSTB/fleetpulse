package com.fleetpulse.gpsgateway.adapters.out.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The adapter against a real Redis, with the same image as infra/compose.yaml. */
@Testcontainers(disabledWithoutDocker = true)
class RedisGpsTraceAdapterTests {
    @Container
    private static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7.4.12-alpine").withExposedPorts(6379);
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    private final UUID vehicle = UUID.randomUUID();
    private LettuceConnectionFactory connection;
    private RedisGpsTraceAdapter traces;

    @BeforeEach
    void connect() {
        connection = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getFirstMappedPort());
        connection.afterPropertiesSet();
        connection.start();
        traces = new RedisGpsTraceAdapter(new StringRedisTemplate(connection));
    }

    @AfterEach
    void disconnect() {
        connection.destroy();
    }

    @Test
    void aGpsThatNeverReportedHasOnlyThePhoneTime() {
        traces.forgetPhone(vehicle);
        assertThat(traces.find(vehicle)).isEqualTo(GpsTrace.NOTHING);

        GpsTrace covered = new GpsTrace(Instant.EPOCH, null, null, null, NOW, NOW.plusSeconds(9));
        traces.savePhone(vehicle, covered);
        assertThat(traces.find(vehicle)).isEqualTo(covered);
    }

    @Test
    void keepsTheNewestLocationAndTheEngineOfTheLastReport() {
        traces.gpsSeen(vehicle, NOW, position(NOW, -0.18), true);
        traces.gpsSeen(vehicle, NOW.plusSeconds(1), position(NOW.minusSeconds(60), -0.50), null);
        traces.gpsSeen(vehicle, NOW.plusSeconds(2), null, false);

        assertThat(traces.find(vehicle)).isEqualTo(new GpsTrace(
                NOW.plusSeconds(2), new GpsTrace.Fix(NOW, -0.18, -78.46), false, null, null, null));
    }

    @Test
    void aReportOfTheGpsKeepsWhatThePhoneSavedAndANewSessionForgetsTheComparison() {
        traces.gpsSeen(vehicle, NOW, null, true);
        traces.savePhone(vehicle, new GpsTrace(NOW, null, true, false, NOW, NOW.plusSeconds(9)));
        traces.gpsSeen(vehicle, NOW.plusSeconds(20), null, null);
        assertThat(traces.find(vehicle)).isEqualTo(
                new GpsTrace(NOW.plusSeconds(20), null, true, false, NOW, NOW.plusSeconds(9)));

        traces.forgetPhone(vehicle);
        assertThat(traces.find(vehicle).phoneNear()).isNull();
    }

    private static Position position(Instant at, double lat) {
        return new Position("111", lat, -78.46, at, null, null, null);
    }
}
