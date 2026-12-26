package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripStatus;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:history-range", "fleetpulse.trips.enabled=false",
        "fleetpulse.alerts.enabled=false"})
@AutoConfigureMockMvc
class HistoryRangeHttpTests {
    @Autowired MockMvc mvc;
    @MockitoBean(name = "redisChannels") RedisMessageListenerContainer redis;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean UserProfilePort profiles;
    @MockitoBean TripPort trips;
    @MockitoBean AlertPort alerts;
    private final LocalDate today = LocalDate.now(VehicleStatsCalculator.ZONE);

    @ParameterizedTest
    @ValueSource(strings = {"trips", "alerts"})
    void answersAClearErrorForEachWrongRequest(String list) throws Exception {
        user("ACCOUNT_ADMIN");
        error(list, "bad", today, 400, "INVALID_HISTORY_RANGE", "Invalid history range");
        error(list, today, today.minusDays(1), 400, "INVALID_HISTORY_RANGE", "Invalid history range");
        error(list, today.minusDays(30), today, 403, "HISTORY_OUTSIDE_PLAN", "Your plan does not include these dates");
        user("DRIVER");
        error(list, today, today, 403, "HISTORY_FORBIDDEN", "You cannot read this history");
    }

    @Test
    void returnsTheTripsAndAlertsOfTheRange() throws Exception {
        user("VEHICLE_OWNER");
        var trip = new Trip(UUID.randomUUID(), UUID.randomUUID(), "PCA-1234", TripStatus.ENDED, OffsetDateTime.now(),
                null, null, null, List.of());
        when(trips.listBetween(eq("user"), eq("ENDED"), any(), any())).thenReturn(List.of(trip));
        when(alerts.findVisibleBetween(eq("user"), eq(true), any(), any())).thenReturn(List.of(
                new Alert(UUID.randomUUID(), trip.vehicleId(), AlertType.OVER_SPEED, "75 km/h", Instant.now(), null)));

        request("trips?status=ENDED&", today, today).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(trip.id().toString()));
        request("alerts?active=true&", today, today).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].value").value("75 km/h"));
    }

    private void user(String role) {
        when(decoder.decode("test")).thenReturn(Jwt.withTokenValue("test").subject("user")
                .claim("realm_access", Map.of("roles", List.of(role))).header("alg", "RS256").build());
        when(profiles.findBySubject("user")).thenReturn(Optional.of(new UserProfile(UUID.randomUUID(),
                UUID.randomUUID(), "User", role, Plan.FLEET, null, false)));
    }

    private ResultActions request(String list, Object from, Object to) throws Exception {
        return mvc.perform(get("/api/v1/" + list + "from=" + from + "&to=" + to)
                .header("Authorization", "Bearer test"));
    }

    private void error(String list, Object from, Object to, int status, String code, String message) throws Exception {
        request(list + "?", from, to).andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.message").value(message));
    }
}
