package com.fleetpulse.gpsgateway.adapters.out.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.device.Signal;
import com.fleetpulse.gpsgateway.domain.position.Movement;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

/** The adapter against a real Redis, with the same image as infra/compose.yaml. */
@Testcontainers(disabledWithoutDocker = true)
class RedisLiveStatePublisherTests {
    @Container
    private static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7.4.12-alpine").withExposedPorts(6379);
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    private final DeviceIdentity device =
            new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.PERSONAL, "GT06");
    private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    private final RedisMessageListenerContainer listener = new RedisMessageListenerContainer();
    private LettuceConnectionFactory connection;
    private StringRedisTemplate redis;
    private RedisLiveStatePublisher publisher;

    @BeforeEach
    void connect() {
        connection = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getFirstMappedPort());
        connection.afterPropertiesSet();
        connection.start();
        redis = new StringRedisTemplate(connection);
        publisher = new RedisLiveStatePublisher(redis, JsonMapper.builder().build());
        listener.setConnectionFactory(connection);
        listener.addMessageListener((message, pattern) -> messages.add(
                new String(message.getChannel(), StandardCharsets.UTF_8) + " "
                        + new String(message.getBody(), StandardCharsets.UTF_8)), new PatternTopic("*"));
        listener.afterPropertiesSet();
        listener.start();
    }

    private void publish(Position position) {
        publisher.publish(device, position, Movement.first(position));
    }

    @AfterEach
    void disconnect() throws Exception {
        listener.destroy();
        connection.destroy();
    }

    @Test
    void savesTheStateAndPublishesItOnBothChannels() throws Exception {
        publish(position(NOW, 36.0, true));

        assertThat(state()).containsOnly(entry("lat", "-0.18"), entry("lng", "-78.46"), entry("speed", "36.0"),
                entry("heading", "49.0"), entry("ignition", "true"), entry("last_seen", NOW.toString()),
                entry("place_lat", "-0.18"), entry("place_lng", "-78.46"), entry("place_at", NOW.toString()),
                entry("moving", "true"), entry("moving_since", NOW.toString()));
        assertThat(publisher.find(device.vehicleId())).isEqualTo(Movement.first(position(NOW, 36.0, true)));
        String json = """
                {"type":"position","vehicleId":"%s","time":"%s","lat":-0.18,"lng":-78.46,\
                "speed":36.0,"ignition":true,"movement":{"moving":true,"since":"%s"},"online":true}"""
                .formatted(device.vehicleId(), NOW, NOW);
        assertThat(nextMessage()).isEqualTo("vehicle." + device.vehicleId() + ".position " + json);
        assertThat(nextMessage()).isEqualTo("account." + device.accountId() + ".positions " + json);
    }

    @Test
    void aLatePositionDoesNotMoveTheMarker() throws Exception {
        publish(position(NOW, 36.0, true));
        Map<String, String> before = state();
        nextMessage();
        nextMessage();

        publish(position(NOW.minusSeconds(60), 10.0, false));

        assertThat(state()).isEqualTo(before);
        assertThat(messages.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    /** The same 90 seconds as VehicleStatus of core-api: the map and the list must say the same (FTW-356). */
    @ParameterizedTest
    @CsvSource({"80, true", "100, false"})
    void aPositionOfTheLast90SecondsIsOnline(int seconds, boolean online) throws Exception {
        publish(position(NOW.minusSeconds(seconds), 36.0, true));

        assertThat(nextMessage()).contains("\"online\":" + online);
    }

    @Test
    void aPositionWithoutSpeedOrIgnitionKeepsOnlyTheIgnition() {
        publish(position(NOW.minusSeconds(5), 36.0, true));
        publish(position(NOW, null, null));

        assertThat(state()).containsEntry("ignition", "true").doesNotContainKey("speed");
    }

    @Test
    void aNewIgnitionIsPublishedWithTheLastPosition() throws Exception {
        publish(position(NOW.minusSeconds(600), 0.0, true));
        nextMessage();
        nextMessage();

        publisher.publishStatus(device, engine(true));
        publisher.publishStatus(device, engine(false));

        assertThat(state()).containsEntry("ignition", "false").containsEntry("lat", "-0.18");
        assertThat(nextMessage()).contains("\"ignition\":false", "\"online\":false", "\"lat\":-0.18");
    }

    /** FTW-313: with the engine off, a movement is a tow truck. The last one of the trip is not. */
    @Test
    void theTripEndsWhenTheEngineStopsButATowTruckStillMoves() {
        publish(position(NOW.minusSeconds(5), 36.0, true));
        publisher.publishStatus(device, engine(false));
        assertThat(state()).containsEntry("moving", "false");

        redis.opsForHash().put("vehicle:" + device.vehicleId() + ":state", "moving", "true");
        publisher.publishStatus(device, engine(false));
        assertThat(state()).containsEntry("moving", "true");
    }

    @Test
    void theSameIgnitionOnlySavesTheTimeOfTheData() throws Exception {
        publish(position(NOW.minusSeconds(600), 0.0, false));
        nextMessage();
        nextMessage();

        publisher.publishStatus(device, engine(false));

        assertThat(Instant.parse(state().get("last_data"))).isAfterOrEqualTo(NOW);
        assertThat(state()).containsEntry("last_seen", NOW.minusSeconds(600).toString());
        assertThat(messages.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void anIgnitionBeforeTheFirstPositionIsNotSaved() {
        publisher.publishStatus(device, engine(true));

        assertThat(state()).isEmpty();
    }

    @Test
    void theBatteryAndThePowerArePublishedOnlyWhenTheyChange() throws Exception {
        publish(position(NOW, 0.0, true));
        nextMessage();
        nextMessage();

        publisher.publishStatus(device, new DeviceStatus(true, 60, false));
        publisher.publishStatus(device, new DeviceStatus(true, 60, false));

        assertThat(state()).containsEntry("battery", "60").containsEntry("powered", "false");
        assertThat(nextMessage()).contains("\"battery\":60", "\"powered\":false");
        nextMessage();
        assertThat(messages.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void theSignalsTravelWithTheStateOfTheVehicle() throws Exception {
        publish(new Position("111", -0.18, -78.46, NOW, 36.0, 49.0, true, 5, null));
        assertThat(nextMessage()).contains("\"gpsSignal\":\"WEAK\"");
        nextMessage();

        publisher.publishStatus(device, new DeviceStatus(true, 100, true, Signal.GOOD, null));
        assertThat(nextMessage()).contains("\"mobileSignal\":\"GOOD\"", "\"gpsSignal\":\"WEAK\"");

        publisher.publishStatus(device, new DeviceStatus(true, null, null, null, Signal.NONE));
        assertThat(state()).containsEntry("gps_signal", "NONE").containsEntry("mobile_signal", "GOOD");
    }

    @Test
    void aPhoneHasOnlyTheSignalOfItsGps() {
        publish(new Position("111", -0.18, -78.46, NOW.minusSeconds(9), 36.0, 49.0, true, 13, null));
        publisher.publishStatus(device, new DeviceStatus(true, 100, true, Signal.GOOD, null));

        publish(new Position("222", -0.18, -78.46, NOW, 36.0, 49.0, null, null, 45.0));
        publisher.publishStatus(device, new DeviceStatus(null, 14, null));
        assertThat(state()).containsEntry("gps_signal", "WEAK").doesNotContainKey("mobile_signal");

        publish(position(NOW.plusSeconds(9), 36.0, null));
        assertThat(state()).doesNotContainKey("gps_signal");
    }

    /** last_data keeps a parked vehicle with signal, and a phone says nothing about the engine. */
    @Test
    void aPhoneReplacesTheBatteryOfTheGpsAndForgetsItsPowerAndEngine() {
        publish(position(NOW, 0.0, null));
        publisher.publishStatus(device, new DeviceStatus(false, 60, false));

        publisher.publishStatus(device, new DeviceStatus(null, 14, null));

        assertThat(state()).containsEntry("battery", "14").doesNotContainKeys("powered", "last_data", "ignition");
    }

    private static DeviceStatus engine(boolean on) {
        return new DeviceStatus(on, null, null);
    }

    private Map<String, String> state() {
        return redis.<String, String>opsForHash().entries("vehicle:" + device.vehicleId() + ":state");
    }

    private String nextMessage() throws InterruptedException {
        return messages.poll(5, TimeUnit.SECONDS);
    }

    private static Position position(Instant recordedAt, Double speed, Boolean ignition) {
        return new Position("111", -0.18, -78.46, recordedAt, speed, 49.0, ignition);
    }
}
