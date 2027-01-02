package com.fleetpulse.coreapi.adapters.in.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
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
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/** FTW-44: who may call each query, and the read-only account rule. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:graphql-security;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class FleetGraphqlSecurityTests {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String SUMMARY = "{ fleetSummary { vehicles online onTrip activeAlerts } }";
    private static final String HISTORY =
            "{ routeHistory(vehicleId: \"11111111-1111-1111-1111-111111111111\", from: \"2026-01-01T00:00:00Z\", to: \"2026-01-01T01:00:00Z\") { time } }";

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
    private AccountPort accounts;
    @MockitoBean
    private AlertPort alerts;
    @MockitoBean
    private TripPort trips;

    @Test
    void withoutATokenOrWithABadOneTheEndpointAnswers401LikeRest() throws Exception {
        mvc.perform(post("/api/v1/graphql").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("query", SUMMARY))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        when(decoder.decode("bad")).thenThrow(new BadJwtException("Invalid token"));
        mvc.perform(post("/api/v1/graphql").header("Authorization", "Bearer bad")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("query", SUMMARY))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyTheAccountAdminReadsFleetSummary() throws Exception {
        forbidden("VEHICLE_OWNER");
        forbidden("DRIVER");
    }

    @Test
    void onlyAdminAndOwnerReadRouteHistory() throws Exception {
        forbidden("DRIVER");
    }

    @Test
    void theThreeRolesListVehicles() throws Exception {
        UUID vehicle = UUID.randomUUID();
        when(catalog.findVisibleTo("owner-a", VehicleState.ACTIVE)).thenReturn(List.of(summary(vehicle)));
        when(catalog.findVisibleTo("driver-a", VehicleState.ACTIVE)).thenReturn(List.of(summary(vehicle)));

        // ACCOUNT_ADMIN lists vehicles in FleetGraphqlTests; owner and driver are checked here.
        for (String role : List.of("VEHICLE_OWNER", "DRIVER")) {
            String subject = "owner-a".equals(role) ? "owner-a" : "driver-a";
            when(decoder.decode(subject + "-token")).thenReturn(token(subject, role));
            graphql(subject + "-token", role, "{ vehicles { id plate online activeAlerts } }")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.vehicles[0].id").value(vehicle.toString()))
                    .andExpect(jsonPath("$.data.vehicles[0].online").value(false))
                    .andExpect(jsonPath("$.data.vehicles[0].activeAlerts").isEmpty());
        }
    }

    @Test
    void aReadOnlyAccountMayQueryBecauseThereAreNoMutations() throws Exception {
        // The account is read-only (FTW-116): the interceptor must still allow /api/v1/graphql (FTW-44).
        when(decoder.decode("admin-token")).thenReturn(token("admin-a", "ACCOUNT_ADMIN"));
        when(profiles.findBySubject("admin-a")).thenReturn(Optional.of(profile("ACCOUNT_ADMIN", Plan.FLEET)));
        when(accounts.findBySubject("admin-a")).thenReturn(Optional.of(
                new Account(UUID.randomUUID(), Plan.FLEET, AccountStatus.READ_ONLY, 0, 0)));
        when(alerts.findVisible("admin-a", true)).thenReturn(List.of());
        when(trips.list("admin-a", "ACTIVE")).thenReturn(List.of());

        graphql("admin-token", "ACCOUNT_ADMIN", SUMMARY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fleetSummary.vehicles").value(0));
    }

    private void forbidden(String role) throws Exception {
        String subject = "owner-a".equals(role) ? "owner-a" : "driver-a";
        when(decoder.decode(subject + "-token")).thenReturn(token(subject, role));
        graphql(subject + "-token", role, SUMMARY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.errors[0].message").value("Your role does not allow this action"));
        if ("DRIVER".equals(role)) {
            graphql(subject + "-token", role, HISTORY)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        }
    }

    private ResultActions graphql(String token, String role, String query) throws Exception {
        return mvc.perform(post("/api/v1/graphql")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(Map.of("query", query))));
    }

    private static Jwt token(String subject, String role) {
        return Jwt.withTokenValue(subject + "-token").header("alg", "RS256").subject(subject)
                .claim("realm_access", Map.of("roles", List.of(role))).build();
    }

    private static UserProfile profile(String role, Plan plan) {
        return new UserProfile(UUID.randomUUID(), UUID.randomUUID(), "User", role, plan, AccountStatus.ACTIVE, false);
    }

    private static VehicleSummary summary(UUID id) {
        return new VehicleSummary(id, "A-001", VehicleType.CAR, "Model", null, List.of(),
                new GpsDeviceInfo(null, "PHONE", "INSTALLED"));
    }
}