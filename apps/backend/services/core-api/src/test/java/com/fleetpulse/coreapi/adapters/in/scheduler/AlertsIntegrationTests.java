package com.fleetpulse.coreapi.adapters.in.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.usecase.MonitorAlertsUseCase;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.RedisFixtures;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "fleetpulse.alerts.enabled=false")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AlertsIntegrationTests {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = FleetPulseContainers.mongo();
    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired AlertPort alerts;
    @Autowired LiveStatePort liveStates;
    @MockitoBean JwtDecoder decoder;
    @MockitoSpyBean StringRedisTemplate redis;
    private VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
        RedisFixtures.clear(redis);
        when(decoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "RS256").subject(call.getArgument(0))
                .claim("realm_access", Map.of("roles", List.of("driver-a".equals(call.getArgument(0)) ? "DRIVER" : "ACCOUNT_ADMIN")))
                .issuedAt(Instant.now()).build());
    }

    @Test
    void concurrentJobsAndRepeatedPositionsOpenAndPublishOnce() throws Exception {
        jdbc.sql("UPDATE vehicle SET speed_limit = 70 WHERE id = ?").param(fixtures.vehicleA1).update();
        RedisFixtures.writeLiveState(redis, fixtures.vehicleA1, Map.of(
                "lat", "0", "lng", "0", "speed", "75", "ignition", "true",
                "last_seen", Instant.now().toString()));
        clearInvocations(redis);
        var first = new AlertMonitorJob(new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy()));
        var second = new AlertMonitorJob(new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy()));
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> { start.await(); first.monitor(); return null; });
            var two = pool.submit(() -> { start.await(); second.monitor(); return null; });
            start.countDown();
            one.get(10, TimeUnit.SECONDS);
            two.get(10, TimeUnit.SECONDS);
        }
        for (int i = 0; i < 10; i++) {
            RedisFixtures.writeLiveState(redis, fixtures.vehicleA1, Map.of(
                    "lat", "0", "lng", "0", "speed", "75", "ignition", "true",
                    "last_seen", Instant.now().toString()));
            first.monitor();
        }
        assertThat(jdbc.sql("SELECT COUNT(*) FROM alert WHERE vehicle_id = ? AND type = 'OVER_SPEED' AND closed_at IS NULL")
                .param(fixtures.vehicleA1).query(Long.class).single()).isEqualTo(1L);
        verify(redis, times(1)).convertAndSend(eq("account." + fixtures.accountA + ".alerts"), anyString());
    }

    @Test
    void tripInProgressOpensOffRouteOnceAndItsEndClosesIt() {
        startTrip("[[-78.50, 0], [-78.45, 0], [-78.40, 0]]");
        var monitor = new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy());
        reportPosition("0", "-78.45");
        monitor.execute();
        reportPosition("0.02", "-78.45");
        monitor.execute();
        monitor.execute();
        assertThat(offRouteAlerts("closed_at IS NULL")).containsExactly("2224 m from the route");

        jdbc.sql("UPDATE trip SET status = 'ENDED'").update();
        monitor.execute();
        assertThat(offRouteAlerts("closed_at IS NOT NULL")).hasSize(1);
    }

    @Test
    void routeStartedFarFromItsRoadOpensNoOffRoute() {
        startTrip("[[-78.50, 0], [-78.45, 0], [-78.40, 0]]");
        var monitor = new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy());
        reportPosition("0.3", "-78.45");
        monitor.execute();
        reportPosition("0", "-78.45");
        monitor.execute();
        assertThat(reachedRoads()).containsExactly(true);

        // The next route of the trip starts without that memory.
        jdbc.sql("UPDATE trip_route SET status = 'ARRIVED'").update();
        jdbc.sql("""
                INSERT INTO trip_route (trip_id, position, origin, destination, planned_geometry, status)
                SELECT trip_id, 2, origin, destination, planned_geometry, 'ACTIVE' FROM trip_route
                """).update();
        reportPosition("0.3", "-78.45");
        monitor.execute();
        assertThat(reachedRoads()).containsExactly(true, false);
        assertThat(offRouteAlerts("TRUE")).isEmpty();
    }

    @Test
    void twoReplicasWithTheSameReadingOpenOneAlertOfEachType() {
        var vehicle = alerts.findMonitored().stream().filter(v -> v.id().equals(fixtures.vehicleA1)).findFirst().orElseThrow();
        var open = new AlertPolicy.Change(AlertPolicy.Action.OPEN, "600 m from the route", Instant.now());
        var decision = new AlertPolicy.Decision(Map.of(AlertType.OFF_ROUTE, open, AlertType.LOW_BATTERY, open), false, false);
        alerts.apply(vehicle, null, decision);
        alerts.apply(vehicle, null, decision);
        assertThat(jdbc.sql("SELECT type FROM alert WHERE vehicle_id = ? ORDER BY type").param(fixtures.vehicleA1)
                .query(String.class).list()).containsExactly("LOW_BATTERY", "OFF_ROUTE");
    }

    @Test
    void anAlertKeepsThePlaceWhereItOpened() throws Exception {
        jdbc.sql("UPDATE vehicle SET speed_limit = 30 WHERE id = ?").param(fixtures.vehicleA1).update();
        var monitor = new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy());
        reportPosition("-0.22", "-78.51");
        monitor.execute();
        reportPosition("-0.30", "-78.60");
        monitor.execute();
        verify(redis).convertAndSend(eq("account." + fixtures.accountA + ".alerts"), contains("\"lat\":-0.22"));

        jdbc.sql("UPDATE vehicle SET speed_limit = 90 WHERE id = ?").param(fixtures.vehicleA1).update();
        monitor.execute();
        mvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer admin-a"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].closedAt").isNotEmpty())
                .andExpect(jsonPath("$[0].lat").value(-0.22))
                .andExpect(jsonPath("$[0].lon").value(-78.51))
                .andExpect(jsonPath("$[0].positionAt").isNotEmpty());
    }

    @Test
    void anSosKeepsItsOwnPlaceAndAnOldAlertHasNone() throws Exception {
        jdbc.sql("""
                WITH a AS (INSERT INTO alert (vehicle_id, type) VALUES (:vehicle, 'SOS') RETURNING id)
                INSERT INTO sos_event (vehicle_id, alert_id, source, position)
                SELECT :vehicle, id, 'APP', '{"lat":-0.1,"lon":-78.4,"at":"2026-12-26T10:00:00Z"}' FROM a
                """).param("vehicle", fixtures.vehicleA1).update();
        jdbc.sql("INSERT INTO alert (vehicle_id, type, started_at) VALUES (?, 'LOW_BATTERY', NOW() - INTERVAL '1 day')")
                .param(fixtures.vehicleA1).update();
        mvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer admin-a"))
                .andExpect(jsonPath("$[0].lat").value(-0.1))
                .andExpect(jsonPath("$[0].positionAt").value("2026-12-26T10:00:00Z"))
                .andExpect(jsonPath("$[1].type").value("LOW_BATTERY"))
                .andExpect(jsonPath("$[1].lat").doesNotExist());
    }

    /** FTW-278: the answer says who unplugged the GPS, and the alert does not close. */
    @Test
    void theDriverSaysItWasMeOnlyOnceAndTheAlertStaysOpen() throws Exception {
        UUID alert = openAlert(fixtures.vehicleA1, "POWER_CUT");
        answer("driver-a", alert, "I changed the battery").andExpect(status().isNoContent());
        answer("admin-a", alert, "Another reason").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer admin-a"))
                .andExpect(jsonPath("$[0].answeredBy").value("driver-a"))
                .andExpect(jsonPath("$[0].answer").value("I changed the battery"))
                .andExpect(jsonPath("$[0].closedAt").doesNotExist());
    }

    @Test
    void nobodyAnswersWithoutReasonNorAnAlertThatIsNotTheirs() throws Exception {
        UUID alert = openAlert(fixtures.vehicleA2, "POWER_CUT");
        answer("admin-a", alert, " ").andExpect(status().isBadRequest());
        answer("driver-a", alert, "It has another driver").andExpect(status().isNotFound());
        answer("admin-b", alert, "It has another account").andExpect(status().isNotFound());
        answer("admin-a", openAlert(fixtures.vehicleA2, "OVER_SPEED"), "It is not the power").andExpect(status().isNotFound());
        assertThat(jdbc.sql("SELECT COUNT(*) FROM alert WHERE answer IS NOT NULL").query(Integer.class).single()).isZero();
    }

    private UUID openAlert(UUID vehicle, String type) {
        return jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, ?) RETURNING id").param(vehicle).param(type)
                .query(UUID.class).single();
    }

    private ResultActions answer(String subject, UUID alert, String reason) throws Exception {
        return mvc.perform(post("/api/v1/alerts/{id}/answer", alert).header("Authorization", "Bearer " + subject)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"" + reason + "\"}"));
    }

    @Test
    void straightLineRouteOpensNoOffRoute() {
        startTrip("[[-78.50, 0], [-78.40, 0]]");
        reportPosition("0.02", "-78.45");
        new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy()).execute();
        assertThat(offRouteAlerts("TRUE")).isEmpty();
    }

    @Test
    void betweenRoutesOpensNoOffRouteAlert() {
        startTrip("[[-78.50, 0], [-78.45, 0], [-78.40, 0]]");
        jdbc.sql("UPDATE trip_route SET status = 'ARRIVED'").update();
        jdbc.sql("""
                INSERT INTO trip_route (trip_id, position, origin, destination, planned_geometry, status)
                SELECT trip_id, 2, origin, destination, planned_geometry, 'PLANNED' FROM trip_route
                """).update();
        reportPosition("0.02", "-78.45");
        new MonitorAlertsUseCase(alerts, liveStates, new AlertPolicy()).execute();
        assertThat(offRouteAlerts("TRUE")).isEmpty();
    }

    private void startTrip(String coordinates) {
        jdbc.sql("""
                WITH t AS (INSERT INTO trip (vehicle_id, status) VALUES (:vehicle, 'ACTIVE') RETURNING id)
                INSERT INTO trip_route (trip_id, position, origin, destination, planned_geometry, status)
                SELECT id, 1, '{"lat":0,"lon":-78.5}', '{"lat":0,"lon":-78.4}', CAST(:geometry AS jsonb), 'ACTIVE' FROM t
                """).param("vehicle", fixtures.vehicleA1)
                .param("geometry", "{\"type\":\"LineString\",\"coordinates\":" + coordinates + "}").update();
    }

    private void reportPosition(String lat, String lon) {
        RedisFixtures.writeLiveState(redis, fixtures.vehicleA1, Map.of(
                "lat", lat, "lng", lon, "speed", "40", "last_seen", Instant.now().toString()));
    }

    private List<Boolean> reachedRoads() {
        return jdbc.sql("SELECT reached_road FROM trip_route ORDER BY position").query(Boolean.class).list();
    }

    private List<String> offRouteAlerts(String condition) {
        return jdbc.sql("SELECT value FROM alert WHERE vehicle_id = ? AND type = 'OFF_ROUTE' AND " + condition)
                .param(fixtures.vehicleA1).query(String.class).list();
    }

    @Test
    void activeFilterHidesClosedAlerts() throws Exception {
        jdbc.sql("INSERT INTO alert (vehicle_id, type, closed_at) VALUES (?, 'NO_SIGNAL', NULL), (?, 'OVER_SPEED', NOW())")
                .param(fixtures.vehicleA1).param(fixtures.vehicleA1).update();
        mvc.perform(get("/api/v1/alerts?active=true").header("Authorization", "Bearer admin-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("NO_SIGNAL"));
        mvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer admin-a"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void userWithoutAccountIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer nobody")).andExpect(status().isForbidden());
    }

    @Test
    void driverListsOnlyAlertsForAssignedVehicles() throws Exception {
        jdbc.sql("INSERT INTO alert (vehicle_id, type, value) VALUES (?, 'NO_SIGNAL', 'late'), (?, 'ENGINE_ON', 'on'), (?, 'OVER_SPEED', 'fast')")
                .param(fixtures.vehicleA1).param(fixtures.vehicleA2).param(fixtures.vehicleB1).update();
        mvc.perform(get("/api/v1/alerts").header("Authorization", "Bearer driver-a"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vehicleId").value(fixtures.vehicleA1.toString()));
    }

    @Test
    void alertsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/alerts")).andExpect(status().isUnauthorized());
    }
}
