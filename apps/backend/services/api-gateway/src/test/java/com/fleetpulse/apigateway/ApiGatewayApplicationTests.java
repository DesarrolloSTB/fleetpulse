package com.fleetpulse.apigateway;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import com.fleetpulse.apigateway.filter.RequestIdWebFilter;
import com.fleetpulse.apigateway.filter.SecurityHeadersWebFilter;
import com.fleetpulse.apigateway.ratelimit.RateLimitStore;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Edge integration tests: 401 without token, valid token proxying, 429 rate
 * limit, X-Request-Id propagation, and security headers.
 *
 * <p>Uses an in-process JDK HttpServer stub for upstream services and an
 * in-memory RateLimitStore so tests run without Docker/Redis.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "fleetpulse.ratelimit.window-seconds=3600",
        "fleetpulse.ratelimit.routes.track=1",
        "fleetpulse.ratelimit.routes.track-root=1",
        "fleetpulse.ratelimit.routes.osmand=1",
        "management.health.redis.enabled=false"
    })
@AutoConfigureWebTestClient
class ApiGatewayApplicationTests {

    private static final String BODY_OK = "{\"source\":\"stub-core-api\"}";

    private static final AtomicReference<String> forwardedRequestId = new AtomicReference<>();

    private static HttpServer stub;

    private static final String BODY_GPS = "{\"source\":\"stub-gps-gateway\"}";
    private static HttpServer gpsStub;

    @DynamicPropertySource
    static void coreApiUri(DynamicPropertyRegistry registry) throws IOException {
        if (stub == null) {
            stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            stub.createContext("/api", exchange -> {
                forwardedRequestId.set(exchange.getRequestHeaders().getFirst(RequestIdWebFilter.HEADER));
                byte[] body = BODY_OK.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                String origin = exchange.getRequestHeaders().getFirst("Origin");
                if (origin != null) {
                    exchange.getResponseHeaders().add("Access-Control-Allow-Origin", origin);
                    exchange.getResponseHeaders().add("Access-Control-Allow-Credentials", "true");
                    exchange.getResponseHeaders().add("Vary", "Origin");
                }
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            stub.createContext("/ws", exchange -> {
                exchange.sendResponseHeaders(200, -1);
                exchange.close();
            });
            stub.start();
        }
        registry.add("CORE_API_URI", () -> "http://127.0.0.1:" + stub.getAddress().getPort());
        if (gpsStub == null) {
            gpsStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            gpsStub.createContext("/api/osmand", exchange -> {
                byte[] body = BODY_GPS.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            gpsStub.createContext("/api/v1/tracker", exchange -> {
                byte[] body = BODY_GPS.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            gpsStub.start();
        }
        registry.add("GPS_GATEWAY_UPSTREAM", () -> "http://127.0.0.1:" + gpsStub.getAddress().getPort());
    }

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    @Autowired
    WebTestClient client;

    @Autowired
    RateLimitStore rateLimitStore;

    @LocalServerPort
    int port;

    @BeforeEach
    void stubDecoder() {
        ((InMemoryRateLimitStore) rateLimitStore).clear();
        Jwt jwt = new Jwt(
            "valid-token",
            Instant.now(),
            Instant.now().plusSeconds(300),
            Map.of("alg", "RS256"),
            Map.of("sub", "tester", "scope", "fleet"));
        when(jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));
    }

    /** The browser sends its origin in the handshake; the list is the same as in CORS. */
    @Test
    void webSocketAcceptsOnlyTheOriginsOfTheApps() {
        openWebSocket("http://localhost:5173").join().abort();

        assertThatThrownBy(() -> openWebSocket("https://evil.example").join())
                .cause().isInstanceOfSatisfying(WebSocketHandshakeException.class,
                        error -> assertThat(error.getResponse().statusCode()).isEqualTo(403));
    }

    private CompletableFuture<WebSocket> openWebSocket(String origin) {
        return HttpClient.newHttpClient().newWebSocketBuilder().header("Origin", origin)
                .buildAsync(URI.create("ws://localhost:" + port + "/ws"), new WebSocket.Listener() { });
    }

    @Test
    void healthIsPublicAndDoesNotNeedToken() {
        client.get().uri("/actuator/health")
            .exchange()
            .expectStatus().isOk();
    }

    @Test
    void withoutTokenReturns401AndNeverReachesBackend() {
        forwardedRequestId.set(null);

        client.get().uri("/api/vehicles")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED);

        org.junit.jupiter.api.Assertions.assertNull(forwardedRequestId.get(),
            "unauthenticated request must not reach backend");
    }

    @Test
    void invalidTokenReturns401() {
        when(jwtDecoder.decode(anyString()))
            .thenReturn(Mono.error(new BadJwtException("invalid signature")));

        client.get().uri("/api/vehicles")
            .header("Authorization", "Bearer invalid-token")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void validTokenIsProxiedToCoreApi() {
        forwardedRequestId.set(null);

        client.get().uri("/api/vehicles")
            .header("Authorization", "Bearer valid-token")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo(BODY_OK);

        org.junit.jupiter.api.Assertions.assertNotNull(forwardedRequestId.get(),
            "X-Request-Id must be propagated to backend");
    }

    @Test
    void imeiHeaderDoesNotAvoidTheTrackLimit() {
        client.get().uri("/api/public/track/a").header("X-IMEI", "1").exchange().expectStatus().isOk();
        client.get().uri("/api/public/track/a").header("X-IMEI", "2").exchange()
            .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void imeiQueryDoesNotAvoidTheTrackLimit() {
        client.get().uri("/api/public/track/a?imei=1").exchange().expectStatus().isOk();
        client.get().uri("/api/public/track/a?imei=2").exchange()
            .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    // With trusted-hops=1 the gateway reads the last X-Forwarded-For entry, so a spoofed
    // first entry cannot pick a new counter (FTW-50 audit fix).
    @Test
    void theFirstForwardedForEntryDoesNotAvoidTheTrackLimit() {
        client.get().uri("/api/public/track/a").header("X-Forwarded-For", "1.1.1.1, 2.2.2.2").exchange()
            .expectStatus().isOk();
        client.get().uri("/api/public/track/a").header("X-Forwarded-For", "3.3.3.3, 2.2.2.2").exchange()
            .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void exceedingRateLimitReturns429() {
        client.get().uri("/api/public/track/abc123")
            .exchange()
            .expectStatus().isOk();

        client.get().uri("/api/public/track/abc123")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
            .expectHeader().exists("X-RateLimit-Limit")
            .expectHeader().exists("Retry-After");
    }

    @Test
    void osmandPositionsGoToGpsGatewayWithoutToken() {
        client.post().uri("/api/osmand?id=356938035643809&lat=-0.22&lon=-78.49&timestamp=1765368000")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo(BODY_GPS);
    }

    @Test
    void trackerRoutesGoToGpsGatewayWithoutToken() {
        client.post().uri("/api/v1/tracker/000000000000001/stop")
            .header("X-Tracker-Token", "token")
            .header("Content-Type", "application/json")
            .bodyValue("{\"stoppedAt\":\"2026-12-20T12:00:00Z\"}")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo(BODY_GPS);
    }

    @Test
    void osmandRateLimitIsPerImeiNotPerIp() {
        String position = "/api/osmand?lat=0&lon=0&timestamp=1765368000&id=";
        client.post().uri(position + "111111111111111").exchange().expectStatus().isOk();
        client.post().uri(position + "222222222222222").exchange().expectStatus().isOk();
        client.post().uri(position + "111111111111111").exchange()
            .expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void paymentWebhookIsPublicButOtherWebhookPathsNeedToken() {
        client.post().uri("/api/v1/webhooks/payments")
            .header("Content-Type", "application/json")
            .header("Stripe-Signature", "t=1,v1=abc")
            .bodyValue("{\"id\":\"evt_1\"}")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo(BODY_OK);

        client.post().uri("/api/v1/webhooks/other")
            .header("Content-Type", "application/json")
            .bodyValue("{}")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void publicTrackDoesNotRequireToken() {
        client.get().uri("/api/public/track/anonymous")
            .exchange()
            .expectStatus().isOk()
            .expectBody(String.class).isEqualTo(BODY_OK);
    }

    @Test
    void webSocketHandshakeDoesNotRequireToken() {
        client.get().uri("/ws")
            .exchange()
            .expectStatus().isOk();
    }

    @Test
    void requestIdIsGeneratedWhenMissing() {
        client.get().uri("/api/vehicles")
            .header("Authorization", "Bearer valid-token")
            .exchange()
            .expectStatus().isOk()
            .expectHeader().value(RequestIdWebFilter.HEADER, value ->
                org.junit.jupiter.api.Assertions.assertFalse(value.isBlank()));
    }

    @Test
    void requestIdFromClientIsEchoedAndPropagated() {
        forwardedRequestId.set(null);

        client.get().uri("/api/vehicles")
            .header("Authorization", "Bearer valid-token")
            .header(RequestIdWebFilter.HEADER, "ci-abc-123")
            .exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals(RequestIdWebFilter.HEADER, "ci-abc-123");

        org.junit.jupiter.api.Assertions.assertEquals("ci-abc-123", forwardedRequestId.get());
    }

    @Test
    void requestIdIsPresentOnUnauthorizedResponsesToo() {
        client.get().uri("/api/vehicles")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED)
            .expectHeader().exists(RequestIdWebFilter.HEADER);
    }

    @Test
    void corsHeadersAreNotDuplicatedWhenCoreApiAlsoSendsThem() {
        client.get().uri("/api/vehicles")
            .header("Authorization", "Bearer valid-token")
            .header("Origin", "http://localhost:5173")
            .exchange()
            .expectStatus().isOk()
            .expectHeader().values("Access-Control-Allow-Origin", values ->
                org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("http://localhost:5173"), values))
            .expectHeader().values("Access-Control-Allow-Credentials", values ->
                org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("true"), values));
    }

    @Test
    void docsRedirectToThePage() {
        client.get().uri("/api/docs").exchange()
            .expectStatus().isEqualTo(HttpStatus.PERMANENT_REDIRECT)
            .expectHeader().location("/api/docs/");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "init.js", "swagger-ui-bundle.js", "swagger-ui.css", "openapi.yaml", "components.yaml",
        "paths/account.yaml", "paths/assistant.yaml", "paths/devices.yaml", "paths/public.yaml",
        "paths/trips.yaml", "paths/vehicles.yaml"
    })
    void docsFilesArePublic(String file) {
        client.get().uri("/api/docs/" + file).exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals("Cache-Control", "no-cache")
            .expectHeader().exists(SecurityHeadersWebFilter.CSP)
            .expectHeader().exists(SecurityHeadersWebFilter.HSTS)
            .expectHeader().valueEquals(SecurityHeadersWebFilter.X_CONTENT_TYPE, "nosniff")
            .expectHeader().valueEquals(SecurityHeadersWebFilter.X_FRAME, "DENY")
            .expectHeader().exists(SecurityHeadersWebFilter.REFERRER)
            .expectHeader().exists(SecurityHeadersWebFilter.PERMISSIONS);
    }

    @Test
    void missingDocsFileReturnsNotFound() {
        client.get().uri("/api/docs/paths/missing.yaml").exchange().expectStatus().isNotFound();
    }

    @Test
    void docsOnlyAllowAnonymousReads() {
        client.post().uri("/api/docs/init.js").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/v1/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void securityHeadersArePresent() {
        client.get().uri("/actuator/health")
            .exchange()
            .expectStatus().isOk()
            .expectHeader().valueEquals(SecurityHeadersWebFilter.X_CONTENT_TYPE, "nosniff")
            .expectHeader().valueEquals(SecurityHeadersWebFilter.X_FRAME, "DENY")
            .expectHeader().exists(SecurityHeadersWebFilter.CSP)
            .expectHeader().valueEquals(SecurityHeadersWebFilter.HSTS, SecurityHeadersWebFilter.HSTS_VALUE)
            .expectHeader().valueEquals(
                SecurityHeadersWebFilter.REFERRER, "strict-origin-when-cross-origin")
            .expectHeader().valueEquals(
                SecurityHeadersWebFilter.PERMISSIONS, SecurityHeadersWebFilter.PERMISSIONS_VALUE);
    }

    @Test
    void securityHeadersArePresentOnUnauthorizedResponses() {
        client.get().uri("/api/vehicles")
            .exchange()
            .expectStatus().isEqualTo(HttpStatus.UNAUTHORIZED)
            .expectHeader().valueEquals(SecurityHeadersWebFilter.X_CONTENT_TYPE, "nosniff")
            .expectHeader().valueEquals(SecurityHeadersWebFilter.X_FRAME, "DENY")
            .expectHeader().exists(SecurityHeadersWebFilter.CSP)
            .expectHeader().valueEquals(SecurityHeadersWebFilter.HSTS, SecurityHeadersWebFilter.HSTS_VALUE)
            .expectHeader().exists(SecurityHeadersWebFilter.REFERRER)
            .expectHeader().valueEquals(
                SecurityHeadersWebFilter.PERMISSIONS, SecurityHeadersWebFilter.PERMISSIONS_VALUE);
    }

    @TestConfiguration
    static class InMemoryRateLimitConfig {

        @Bean
        @Primary
        RateLimitStore rateLimitStore() {
            return new InMemoryRateLimitStore();
        }
    }

    static final class InMemoryRateLimitStore implements RateLimitStore {

        private final ConcurrentHashMap<String, long[]> counters = new ConcurrentHashMap<>();

        @Override
        public Mono<Long> increment(String key, Duration ttl) {
            return Mono.fromCallable(() -> {
                long now = System.currentTimeMillis();
                long[] entry = counters.compute(key, (ignored, current) -> {
                    if (current == null || current[1] <= now) {
                        return new long[] {1L, now + ttl.toMillis()};
                    }
                    current[0]++;
                    return current;
                });
                return entry[0];
            });
        }

        void clear() {
            counters.clear();
        }
    }
}
