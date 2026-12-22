package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.RedisFixtures;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * FTW-55: functional test of GET /api/v1/vehicles from the HTTP request to the real databases.
 *
 * <p>The whole core-api runs (security filters, controller, use case, both adapters) against
 * PostgreSQL, MongoDB and Redis in Docker. core-api has no MongoDB adapter yet, so MongoDB is only
 * checked through /actuator/health. Only Keycloak is replaced: the JwtDecoder is a mock that turns a
 * fixed token into a JWT with a known subject, because starting Keycloak would make the test slow
 * and the signature check is already covered by the FTW-56 security tests.
 */
@SpringBootTest(properties = "management.endpoint.health.show-components=always")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class VehicleApiEndToEndTests {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = FleetPulseContainers.mongo();

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private StringRedisTemplate redis;
    @MockitoBean
    private JwtDecoder decoder;

    private VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
        RedisFixtures.clear(redis);
    }

    @Test
    void adminGetsTheVehiclesOfTheAccountWithLiveStateFromRedis() throws Exception {
        String fiveSecondsAgo = Instant.now().minusSeconds(5).toString();
        RedisFixtures.writeLiveState(redis, fixtures.vehicleA1, Map.of(
                "lat", "-0.224167", "lng", "-78.493333", "speed", "47.2",
                "heading", "180", "ignition", "true", "last_seen", fiveSecondsAgo));

        getVehiclesAs("admin-a")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(fixtures.vehicleA1.toString()))
                .andExpect(jsonPath("$[0].plate").value("A-001"))
                .andExpect(jsonPath("$[0].model").value("Hilux"))
                .andExpect(jsonPath("$[0].watch").value(false))
                .andExpect(jsonPath("$[0].speedLimit").isNumber())
                .andExpect(jsonPath("$[0].driverId").value(fixtures.driverA.toString()))
                .andExpect(jsonPath("$[0].device.imei").value("350000000000001"))
                .andExpect(jsonPath("$[0].device.type").value("PHONE"))
                .andExpect(jsonPath("$[0].live.lat").value(-0.224167))
                .andExpect(jsonPath("$[0].live.lon").value(-78.493333))
                .andExpect(jsonPath("$[0].live.speed").value(47.2))
                .andExpect(jsonPath("$[0].live.online").value(true))
                .andExpect(jsonPath("$[0].live.status").value("ONLINE"))
                .andExpect(jsonPath("$[0].live.stoppedAt").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[0].live.ignition").value(true))
                .andExpect(jsonPath("$[1].plate").value("A-002"))
                .andExpect(jsonPath("$[1].device.installationStatus").value("PENDING"))
                .andExpect(jsonPath("$[1].live").doesNotHaveJsonPath());
    }

    @Test
    void driverOnlyGetsTheAssignedVehicle() throws Exception {
        getVehiclesAs("driver-a")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].plate").value("A-001"));
    }

    @Test
    void userOfAnotherAccountDoesNotSeeAccountAVehicles() throws Exception {
        getVehiclesAs("admin-b")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].plate").value("B-001"));
    }

    @Test
    void userWithoutProfileGetsAnEmptyList() throws Exception {
        getVehiclesAs("no-profile")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        mvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void healthIsUpWithTheRealDatabases() throws Exception {
        // HealthIsPublicTests turns the Redis and MongoDB checks off; here every check is real.
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.mongo.status").value("UP"))
                .andExpect(jsonPath("$.components.redis.status").value("UP"));
    }

    /** Calls the endpoint with a token whose subject is the given Keycloak user id. */
    private ResultActions getVehiclesAs(String subject) throws Exception {
        when(decoder.decode("e2e-token")).thenReturn(Jwt.withTokenValue("e2e-token")
                .header("alg", "RS256").subject(subject)
                .claim("realm_access", Map.of("roles", List.of(subject.equals("driver-a") ? "DRIVER" : "ACCOUNT_ADMIN"))).build());
        return mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer e2e-token"));
    }
}
