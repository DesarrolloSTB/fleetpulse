package com.fleetpulse.coreapi.adapters.in.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripStatus;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** FTW-44: the four GraphQL queries against the same mocked ports the REST uses. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:graphql;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class FleetGraphqlTests {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String SUBJECT = "admin-a";
    private static final String TOKEN = "admin-token";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean(name = "redisChannels")
    private RedisMessageListenerContainer redisChannels;
    @MockitoBean
    private UserProfilePort profiles;
    @MockitoBean
    private VehicleCatalogPort catalog;
    @MockitoBean
    private LiveStatePort live;
    @MockitoBean
    private VehicleHistoryPort history;
    @MockitoBean
    private AccountPort accounts;
    @MockitoBean
    private AlertPort alerts;
    @MockitoBean
    private TripPort trips;

    private final UUID v1 = UUID.randomUUID();
    private final UUID v2 = UUID.randomUUID();
    private final UUID v3 = UUID.randomUUID();

    @Test
    void vehiclesQueryReturnsVisibleVehiclesWithOnlineStateAndAlerts() throws Exception {
        admin();
        when(catalog.findVisibleTo(SUBJECT, VehicleState.ACTIVE)).thenReturn(List.of(vehicle(v1, "A-001"), vehicle(v2, "A-002"), vehicle(v3, "A-003")));
        when(live.findLiveState(eq(v1), any())).thenReturn(Optional.of(live(VehicleStatus.ONLINE)));
        when(live.findLiveState(eq(v2), any())).thenReturn(Optional.of(live(VehicleStatus.PARKED)));
        when(live.findLiveState(eq(v3), any())).thenReturn(Optional.empty());
        when(alerts.findVisible(SUBJECT, true)).thenReturn(List.of(alert(v1, AlertType.SOS)));

        ResultActions all = graphql("""
                { vehicles { id plate online lastPosition { time lat lng speed ignition battery } activeAlerts } }""");
        all.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vehicles.length()").value(3))
                .andExpect(jsonPath("$.data.vehicles[0].plate").value("A-001"))
                .andExpect(jsonPath("$.data.vehicles[0].online").value(true))
                .andExpect(jsonPath("$.data.vehicles[0].lastPosition.time").value("2026-01-01T12:00:00Z"))
                .andExpect(jsonPath("$.data.vehicles[0].lastPosition.lat").value(-0.2))
                .andExpect(jsonPath("$.data.vehicles[0].lastPosition.lng").value(-78.5))
                .andExpect(jsonPath("$.data.vehicles[0].lastPosition.speed").value(47.2))
                .andExpect(jsonPath("$.data.vehicles[0].activeAlerts[0]").value("SOS"))
                .andExpect(jsonPath("$.data.vehicles[1].online").value(false))
                .andExpect(jsonPath("$.data.vehicles[1].activeAlerts").isEmpty())
                .andExpect(jsonPath("$.data.vehicles[2].online").value(false))
                .andExpect(jsonPath("$.data.vehicles[2].lastPosition").doesNotExist());

        // The app answers JSON with non_null inclusion: a null field is absent, not null.
        graphql("""
                { vehicles(online: true) { id } }""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vehicles.length()").value(1))
                .andExpect(jsonPath("$.data.vehicles[0].id").value(v1.toString()));
    }

    @Test
    void vehicleQueryReturnsTheVehicleAndNullForOneTheUserCannotSee() throws Exception {
        admin();
        when(catalog.findVisibleById(SUBJECT, v1)).thenReturn(Optional.of(vehicle(v1, "A-001")));
        when(catalog.findVisibleById(SUBJECT, v2)).thenReturn(Optional.empty());
        when(live.findLiveState(eq(v1), any())).thenReturn(Optional.of(live(VehicleStatus.ONLINE)));
        when(alerts.findVisible(SUBJECT, true)).thenReturn(List.of());

        graphql("{ vehicle(id: \"" + v1 + "\") { id plate online } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vehicle.id").value(v1.toString()))
                .andExpect(jsonPath("$.data.vehicle.plate").value("A-001"))
                .andExpect(jsonPath("$.data.vehicle.online").value(true));

        graphql("{ vehicle(id: \"" + v2 + "\") { id plate } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vehicle").doesNotExist());
    }

    @Test
    void routeHistoryReturnsThePointsOfAVisibleVehicle() throws Exception {
        admin();
        when(catalog.findVisibleById(SUBJECT, v1)).thenReturn(Optional.of(vehicle(v1, "A-001")));
        when(history.read(any(), eq(v1), any(), any(), any(), anyInt())).thenReturn(List.of(new HistoryPoint(
                new BigDecimal("1.5"), new BigDecimal("2.5"), Instant.parse("2026-01-01T12:00:00Z"),
                new BigDecimal("47.2"), null)));

        graphql(historyQuery(Instant.now().minusSeconds(3600), Instant.now()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.routeHistory.length()").value(1))
                .andExpect(jsonPath("$.data.routeHistory[0].time").value("2026-01-01T12:00:00Z"))
                .andExpect(jsonPath("$.data.routeHistory[0].lat").value(1.5))
                .andExpect(jsonPath("$.data.routeHistory[0].lng").value(2.5))
                .andExpect(jsonPath("$.data.routeHistory[0].speed").value(47.2));
    }

    @Test
    void routeHistoryOfAVehicleTheUserCannotSeeAnswersNotFound() throws Exception {
        admin();
        when(catalog.findVisibleById(SUBJECT, v2)).thenReturn(Optional.empty());

        graphql(historyQuery(Instant.now().minusSeconds(3600), Instant.now()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.errors[0].message").value("Vehicle not found"));
    }

    @Test
    void routeHistoryOutsideThePlanDaysAnswersForbiddenLikeRest() throws Exception {
        when(decoder.decode(TOKEN)).thenReturn(token("ACCOUNT_ADMIN"));
        when(profiles.findBySubject(SUBJECT)).thenReturn(Optional.of(profile("ACCOUNT_ADMIN", Plan.PERSONAL)));
        when(catalog.findVisibleById(SUBJECT, v1)).thenReturn(Optional.of(vehicle(v1, "A-001")));

        // A Personal plan keeps 7 days: 40 days ago is outside the plan, the same rule as REST history.
        graphql(historyQuery(Instant.now().minusSeconds(40 * 24 * 3600), Instant.now().minusSeconds(35 * 24 * 3600)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.errors[0].message").value("You cannot read this history"));
    }

    @Test
    void fleetSummaryReturnsTheSameNumbersAsRestForTheSameData() throws Exception {
        admin();
        when(catalog.findVisibleTo(SUBJECT, VehicleState.ACTIVE)).thenReturn(List.of(vehicle(v1, "A-001"), vehicle(v2, "A-002"), vehicle(v3, "A-003")));
        when(live.findLiveState(eq(v1), any())).thenReturn(Optional.of(live(VehicleStatus.ONLINE)));
        when(live.findLiveState(eq(v2), any())).thenReturn(Optional.of(live(VehicleStatus.PARKED)));
        when(live.findLiveState(eq(v3), any())).thenReturn(Optional.empty());
        when(alerts.findVisible(SUBJECT, true)).thenReturn(List.of(alert(v1, AlertType.SOS), alert(v2, AlertType.OVER_SPEED)));
        // Two ACTIVE trips, one of them twice: onTrip counts vehicles, not trips.
        when(trips.list(SUBJECT, "ACTIVE")).thenReturn(List.of(trip(v1), trip(v1), trip(v2)));

        String summary = graphql("{ fleetSummary { vehicles online onTrip activeAlerts } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fleetSummary.vehicles").value(3))
                .andExpect(jsonPath("$.data.fleetSummary.online").value(1))
                .andExpect(jsonPath("$.data.fleetSummary.onTrip").value(2))
                .andExpect(jsonPath("$.data.fleetSummary.activeAlerts").value(2))
                .andReturn().getResponse().getContentAsString();

        JsonNode restVehicles = JSON.readTree(mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode restAlerts = JSON.readTree(mvc.perform(get("/api/v1/alerts?active=true").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        int restOnline = 0;
        for (int i = 0; i < restVehicles.size(); i++) {
            JsonNode liveState = restVehicles.get(i).get("live");
            if (liveState != null && "ONLINE".equals(liveState.get("status").asString())) {
                restOnline++;
            }
        }

        JsonNode data = JSON.readTree(summary).get("data").get("fleetSummary");
        assertThat(data.get("vehicles").asInt()).isEqualTo(restVehicles.size());
        assertThat(data.get("online").asInt()).isEqualTo(restOnline);
        assertThat(data.get("activeAlerts").asInt()).isEqualTo(restAlerts.size());
    }

    @Test
    void aQueryOverTheComplexityLimitIsRejected() throws Exception {
        admin();
        // The gateway counts requests, so aliases must not repeat an expensive query many times in one.
        graphql(repeatedHistory(4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("NOT_FOUND"));
        graphql(repeatedHistory(5))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.containsString("maximum query complexity exceeded")));
    }

    private String repeatedHistory(int times) {
        return java.util.stream.IntStream.rangeClosed(1, times)
                .mapToObj(i -> "h%d: routeHistory(vehicleId: \"%s\", from: \"2026-01-01T00:00:00Z\", to: \"2026-01-01T01:00:00Z\") { time }"
                        .formatted(i, v1))
                .collect(java.util.stream.Collectors.joining(" ", "{ ", " }"));
    }

    @Test
    void errorsNeverShowSqlClassNamesOrStackTraces() throws Exception {
        admin();
        when(catalog.findVisibleById(SUBJECT, v1)).thenReturn(Optional.of(vehicle(v1, "A-001")));
        when(history.read(any(), eq(v1), any(), any(), any(), anyInt()))
                .thenThrow(new IllegalStateException("jdbc:postgresql://internal/secret failed"));

        graphql(historyQuery(Instant.now().minusSeconds(3600), Instant.now()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("INTERNAL"))
                .andExpect(jsonPath("$.errors[0].message").value("Unexpected error"))
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("jdbc"))));
    }

    private ResultActions graphql(String query) throws Exception {
        return mvc.perform(post("/api/v1/graphql")
                .header("Authorization", "Bearer " + TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("query", query))));
    }

    private String historyQuery(Instant from, Instant to) {
        return "{ routeHistory(vehicleId: \"" + v1 + "\", from: \"" + from + "\", to: \"" + to + "\")"
                + " { time lat lng speed ignition battery } }";
    }

    private void admin() {
        when(decoder.decode(TOKEN)).thenReturn(token("ACCOUNT_ADMIN"));
        when(profiles.findBySubject(SUBJECT)).thenReturn(Optional.of(profile("ACCOUNT_ADMIN", Plan.FLEET)));
        when(accounts.findBySubject(SUBJECT)).thenReturn(Optional.of(
                new Account(UUID.randomUUID(), Plan.FLEET, AccountStatus.ACTIVE, 0, 0)));
        when(alerts.findVisible(SUBJECT, true)).thenReturn(List.of());
        when(trips.list(SUBJECT, "ACTIVE")).thenReturn(List.of());
    }

    private static Jwt token(String role) {
        return Jwt.withTokenValue(TOKEN).header("alg", "RS256").subject(SUBJECT)
                .claim("realm_access", Map.of("roles", List.of(role))).build();
    }

    private static UserProfile profile(String role, Plan plan) {
        return new UserProfile(UUID.randomUUID(), UUID.randomUUID(), "User", role, plan, AccountStatus.ACTIVE, false);
    }

    private static VehicleSummary vehicle(UUID id, String plate) {
        return new VehicleSummary(id, plate, VehicleType.CAR, "Model", null, null,
                new GpsDeviceInfo(null, "PHONE", "INSTALLED"));
    }

    private static LiveState live(VehicleStatus status) {
        Instant recorded = Instant.parse("2026-01-01T12:00:00Z");
        return new LiveState(-0.2, -78.5, 47.2, 180.0, true, recorded, status == VehicleStatus.ONLINE,
                status, null, recorded, 80, true, null, null, null);
    }

    private static Alert alert(UUID vehicle, AlertType type) {
        return new Alert(UUID.randomUUID(), vehicle, type, null, Instant.now(), null, null, null, null);
    }

    private static Trip trip(UUID vehicle) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Trip(UUID.randomUUID(), vehicle, "A-001", TripStatus.ACTIVE, now, now, null, null, List.of());
    }
}