package com.fleetpulse.coreapi.adapters.out.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.vehicle.DeviceReport;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.Movement;
import com.fleetpulse.coreapi.domain.vehicle.Signal;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDevices;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.RedisFixtures;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * FTW-55: the Redis adapter against a real Redis 7.4 (same image as compose).
 *
 * <p>The key and field names (vehicle:&lt;id&gt;:state with lat, lng, speed, heading, last_seen)
 * are the contract with the GPS ingestion side (Confluence 5.3). It is skipped when Docker is not
 * running.
 */
@Testcontainers(disabledWithoutDocker = true)
class RedisLiveStateAdapterRedisTests {

    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Container
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;
    private RedisLiveStateAdapter adapter;

    @BeforeAll
    static void connect() {
        connectionFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(
                REDIS.getHost(), REDIS.getMappedPort(FleetPulseContainers.REDIS_PORT)));
        connectionFactory.afterPropertiesSet();
        connectionFactory.start();
        redis = new StringRedisTemplate(connectionFactory);
    }

    @AfterAll
    static void disconnect() {
        connectionFactory.destroy();
    }

    @BeforeEach
    void cleanRedis() {
        RedisFixtures.clear(redis);
        adapter = new RedisLiveStateAdapter(redis);
    }

    @Test
    void readsEveryFieldOfTheState() {
        UUID vehicle = UUID.randomUUID();
        writeState(vehicle, Map.of(
                "lat", "-0.224167", "lng", "-78.493333", "speed", "47.2",
                "heading", "180", "ignition", "true", "battery", "60", "powered", "false",
                "last_seen", "2026-12-10T11:59:45Z", "mobile_signal", "WEAK"));
        writeState(vehicle, Map.of("gps_signal", "GOOD", "moving", "true", "moving_since", "2026-12-10T11:40:00Z"));

        Optional<LiveState> state = adapter.findLiveState(vehicle, NOW);

        assertThat(state).contains(new LiveState(
                -0.224167, -78.493333, 47.2, 180.0, true, Instant.parse("2026-12-10T11:59:45Z"), true,
                VehicleStatus.ONLINE, null, Instant.parse("2026-12-10T11:59:45Z"), 60, false,
                Signal.GOOD, Signal.WEAK, new Movement(true, Instant.parse("2026-12-10T11:40:00Z"))));
    }

    @Test
    void stopEndsOnlyWhenThePhoneReportsAnotherPosition() {
        UUID vehicle = UUID.randomUUID();
        Instant position = NOW.minusSeconds(5);
        Instant stop = NOW.minusSeconds(2);
        writeState(vehicle, Map.of("lat", "1", "lng", "2", "last_seen", position.toString(),
                "stopped_at", stop.toString(), "last_data", NOW.toString()));

        assertThat(adapter.findLiveState(vehicle, NOW)).contains(new LiveState(
                1, 2, null, null, null, position, false, VehicleStatus.TRACKING_STOPPED, stop, NOW,
                null, null, null, null, null));

        for (Instant resumed : new Instant[] {stop, NOW}) {
            writeState(vehicle, Map.of("last_seen", resumed.toString()));
            assertThat(adapter.findLiveState(vehicle, NOW)).contains(new LiveState(
                    1, 2, null, null, null, resumed, true, VehicleStatus.ONLINE, null, NOW,
                    null, null, null, null, null));
        }
    }

    /** A moving vehicle sends every 10 seconds and a still phone every 60 (FTW-296). */
    @ParameterizedTest(name = "{0} km/h, last position at {1} -> online = {2}")
    @CsvSource({
            "40, 2026-12-10T11:59:45Z, true",   // 15 s before NOW
            "40, 2026-12-10T11:59:30Z, false",  // exactly 30 s: already offline
            "0, 2026-12-10T11:59:00Z, true",    // 60 s
            "0, 2026-12-10T11:58:30Z, false",   // exactly 90 s
    })
    void onlineDependsOnTheAgeAndTheSpeedOfTheLastPosition(String speed, String lastSeen, boolean expectedOnline) {
        UUID vehicle = UUID.randomUUID();
        writeState(vehicle, Map.of("lat", "1", "lng", "2", "speed", speed, "last_seen", lastSeen));

        assertThat(adapter.findLiveState(vehicle, NOW).orElseThrow().online()).isEqualTo(expectedOnline);
    }

    @Test
    void anEnginePacketKeepsAVehicleWithAnOldPositionParked() {
        UUID vehicle = UUID.randomUUID();
        writeState(vehicle, Map.of("lat", "1", "lng", "2", "ignition", "false",
                "last_seen", "2026-12-10T08:00:00Z", "last_data", "2026-12-10T11:57:00Z",
                "moving", "true", "moving_since", "2026-12-10T07:00:00Z"));

        LiveState state = adapter.findLiveState(vehicle, NOW).orElseThrow();
        assertThat(state.status()).isEqualTo(VehicleStatus.PARKED);
        assertThat(state.movement()).as("only while it reports positions").isNull();
    }

    @Test
    void speedHeadingAndIgnitionAreOptional() {
        UUID vehicle = UUID.randomUUID();
        writeState(vehicle, Map.of("lat", "1.5", "lng", "2.5", "last_seen", "2026-12-10T11:59:50Z"));

        LiveState state = adapter.findLiveState(vehicle, NOW).orElseThrow();

        assertThat(state.speed()).isNull();
        assertThat(state.heading()).isNull();
        assertThat(state.ignition()).isNull();
        assertThat(state.battery()).isNull();
        assertThat(state.powered()).isNull();
        assertThat(state.lat()).isEqualTo(1.5);
        assertThat(state.lon()).isEqualTo(2.5);
    }

    @Test
    void returnsEmptyWhenTheVehicleHasNoStateInRedis() {
        assertThat(adapter.findLiveState(UUID.randomUUID(), NOW)).isEmpty();
    }

    @Test
    void onlyReadsTheKeyOfTheRequestedVehicle() {
        writeState(UUID.randomUUID(), Map.of("lat", "1", "lng", "2", "last_seen", "2026-12-10T11:59:50Z"));

        assertThat(adapter.findLiveState(UUID.randomUUID(), NOW)).isEmpty();
    }

    @Test
    void readsTheDevicesThatGpsGatewaySaves() {
        UUID vehicle = UUID.randomUUID();
        assertThat(adapter.findDevices(vehicle, NOW)).isEmpty();

        redis.opsForHash().putAll("vehicle:" + vehicle + ":gps", Map.of(
                "seen_at", "2026-12-10T11:59:00Z", "fix_at", "2026-12-10T11:20:00Z", "ignition", "false",
                "phone_at", "2026-12-10T11:58:00Z", "phone_with_vehicle", "true", "cover_until", ""));

        assertThat(adapter.findDevices(vehicle, NOW)).contains(new VehicleDevices(
                new DeviceReport(Instant.parse("2026-12-10T11:59:00Z"), true),
                new DeviceReport(Instant.parse("2026-12-10T11:58:00Z"), true), true, false));
    }

    private static void writeState(UUID vehicle, Map<String, String> fields) {
        RedisFixtures.writeLiveState(redis, vehicle, fields);
    }
}
