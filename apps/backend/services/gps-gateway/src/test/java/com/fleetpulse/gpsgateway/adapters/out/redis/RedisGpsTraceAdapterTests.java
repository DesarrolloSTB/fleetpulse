package com.fleetpulse.gpsgateway.adapters.out.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.backup.PhoneTrace;
import com.fleetpulse.gpsgateway.domain.backup.Place;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.Map;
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
    private StringRedisTemplate redis;
    private RedisGpsTraceAdapter traces;

    @BeforeEach
    void connect() {
        connection = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getFirstMappedPort());
        connection.afterPropertiesSet();
        connection.start();
        redis = new StringRedisTemplate(connection);
        traces = new RedisGpsTraceAdapter(redis);
    }

    @AfterEach
    void disconnect() {
        connection.destroy();
    }

    @Test
    void aVehicleWithoutReportsHasNothing() {
        assertThat(traces.find(vehicle)).isEqualTo(GpsTrace.NOTHING);
        traces.savePhone(vehicle, PhoneTrace.NOTHING);
        assertThat(traces.find(vehicle)).isEqualTo(GpsTrace.NOTHING);
    }

    @Test
    void keepsTheNewestLocationAndTheEngineOfTheLastReport() {
        traces.gpsSeen(vehicle, NOW, position(NOW, -0.18), true);
        traces.gpsSeen(vehicle, NOW.plusSeconds(1), position(NOW.minusSeconds(60), -0.50), null);
        traces.gpsSeen(vehicle, NOW.plusSeconds(2), null, false);

        assertThat(traces.find(vehicle)).isEqualTo(new GpsTrace(
                NOW.plusSeconds(2), new Place(NOW, -0.18, -78.46), false, PhoneTrace.NOTHING));
    }

    @Test
    void aReportOfTheGpsKeepsWhatThePhoneSaved() {
        PhoneTrace phone = new PhoneTrace(true, new Place(NOW, 1.5, -2), new Place(NOW, 0.00001, 3),
                new Place(NOW, 4, 5), new Place(NOW, 6, 7), NOW, NOW.plusSeconds(9));
        traces.savePhone(vehicle, phone);
        traces.gpsSeen(vehicle, NOW.plusSeconds(20), null, null);
        assertThat(traces.find(vehicle)).isEqualTo(new GpsTrace(NOW.plusSeconds(20), null, null, phone));

        traces.savePhone(vehicle, phone.forgotten());
        assertThat(traces.find(vehicle).phone()).isEqualTo(phone.forgotten());
    }

    @Test
    void savesTheLastSignOfThePhoneForThePanel() {
        UUID other = UUID.randomUUID();
        traces.phoneSeen(vehicle, NOW, true);
        traces.phoneSeen(other, null, false);

        assertThat(redis.opsForHash().entries("vehicle:" + vehicle + ":gps"))
                .containsExactlyInAnyOrderEntriesOf(Map.of("phone_at", NOW.toString(), "phone_with_vehicle", "true"));
        assertThat(redis.opsForHash().get("vehicle:" + other + ":gps", "phone_at")).isEqualTo("");
    }

    private static Position position(Instant at, double lat) {
        return new Position("111", lat, -78.46, at, null, null, null);
    }
}
