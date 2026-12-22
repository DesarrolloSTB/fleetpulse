package com.fleetpulse.coreapi.adapters.in.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.lang.reflect.Type;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * FTW-60: a real STOMP client against the whole core-api, with PostgreSQL, MongoDB and Redis in
 * Docker. A message published in Redis reaches a subscriber that may see the vehicle, and a
 * subscription to a vehicle of another account is rejected. Keycloak is replaced by a mock
 * JwtDecoder whose token value is the user subject, as in VehicleApiEndToEndTests.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "fleetpulse.websocket.redis-forwarding=true")
@Testcontainers(disabledWithoutDocker = true)
class LivePositionsWebSocketTests {

    private static final long TIMEOUT_SECONDS = 5;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = FleetPulseContainers.mongo();

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @LocalServerPort
    private int port;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private StringRedisTemplate redis;
    @MockitoBean
    private JwtDecoder decoder;

    private VehicleFixtures fixtures;
    private WebSocketStompClient client;

    @BeforeEach
    void setUp() {
        fixtures = VehicleFixtures.seed(jdbc);
        when(decoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "RS256").subject(call.getArgument(0)).issuedAt(Instant.now()).build());
        client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
    }

    @AfterEach
    void tearDown() {
        client.stop();
    }

    @Test
    void driverReceivesThePositionOfTheAssignedVehicle() throws Exception {
        String channel = "vehicle." + fixtures.vehicleA1 + ".position";
        String json = "{\"type\":\"position\",\"vehicleId\":\"" + fixtures.vehicleA1 + "\",\"lat\":-0.224167}";
        CompletableFuture<Map<String, Object>> received = new CompletableFuture<>();

        connectAs("driver-a", new StompSessionHandlerAdapter() { })
                .subscribe("/topic/" + channel, frameHandler(received));

        // The subscription and the Redis listener start asynchronously: publish until it arrives.
        for (int i = 0; i < 50 && !received.isDone(); i++) {
            redis.convertAndSend(channel, json);
            Thread.sleep(100);
        }
        assertThat(received.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                .containsEntry("type", "position")
                .containsEntry("vehicleId", fixtures.vehicleA1.toString())
                .containsEntry("lat", -0.224167);
    }

    @Test
    void subscriptionToAVehicleOfAnotherAccountIsRejected() throws Exception {
        CompletableFuture<String> error = new CompletableFuture<>();

        connectAs("driver-a", new StompSessionHandlerAdapter() {
            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                error.complete(headers.getFirst("message"));
            }
        }).subscribe("/topic/vehicle." + fixtures.vehicleB1 + ".position", frameHandler(new CompletableFuture<>()));

        assertThat(error.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotBlank();
    }

    @Test
    void socketWithTokenExpiringInTwoSecondsIsClosedWhileValidTokenStaysOpen() throws Exception {
        when(decoder.decode("short-lived")).thenReturn(Jwt.withTokenValue("short-lived")
                .header("alg", "RS256").subject("driver-a")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(2))
                .build());
        when(decoder.decode("long-lived")).thenReturn(Jwt.withTokenValue("long-lived")
                .header("alg", "RS256").subject("driver-a")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build());

        CompletableFuture<Throwable> shortClosed = new CompletableFuture<>();
        StompSession shortSession = connectAs("short-lived", new StompSessionHandlerAdapter() {
            @Override
            public void handleTransportError(StompSession session, Throwable exception) {
                shortClosed.complete(exception);
            }
        });
        StompSession validSession = connectAs("long-lived", new StompSessionHandlerAdapter() { });

        assertThat(shortClosed.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isNotNull();
        assertThat(shortSession.isConnected()).isFalse();
        assertThat(validSession.isConnected()).isTrue();
    }

    private StompSession connectAs(String subject, StompSessionHandlerAdapter handler) throws Exception {
        StompHeaders connect = new StompHeaders();
        connect.add("Authorization", "Bearer " + subject);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connect, handler)
                .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static StompFrameHandler frameHandler(CompletableFuture<Map<String, Object>> received) {
        return new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                received.complete((Map<String, Object>) payload);
            }
        };
    }
}
