package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:stats-http")
@AutoConfigureMockMvc
class VehicleStatsHttpTests {
    @Autowired
    MockMvc mvc;
    @MockitoBean(name = "redisChannels")
    org.springframework.data.redis.listener.RedisMessageListenerContainer redis;
    @MockitoBean
    JwtDecoder decoder;
    @MockitoBean
    UserProfilePort profiles;
    @MockitoBean
    VehicleCatalogPort vehicles;
    @MockitoBean
    VehicleHistoryPort history;
    @MockitoBean
    AlertPort alerts;

    private final UUID id = UUID.randomUUID();
    private final String url = "/api/v1/vehicles/" + id + "/stats";
    private final LocalDate today = LocalDate.now(VehicleStatsCalculator.ZONE);

    @Test
    void securityBindingAccessAndStatsPayload() throws Exception {
        error(mvc.perform(get(url)), 401, "UNAUTHORIZED", "A valid bearer token is required");
        when(decoder.decode("bad")).thenThrow(new BadJwtException("Invalid token"));
        error(mvc.perform(get(url).header("Authorization", "Bearer bad")),
                401, "UNAUTHORIZED", "A valid bearer token is required");

        when(decoder.decode("test")).thenReturn(Jwt.withTokenValue("test").subject("user")
                .claim("realm_access", Map.of("roles", List.of("ACCOUNT_ADMIN"))).header("alg", "RS256").build());

        error(request(null, today.toString()), 400, "INVALID_STATS_RANGE", "Invalid stats range");
        error(request("bad-date", today.toString()), 400, "INVALID_STATS_RANGE", "Invalid stats range");

        error(request(today.toString(), today.toString()), 403, "NO_ACCOUNT", "You cannot read these stats");

        profile("DRIVER");
        error(request(today.toString(), today.toString()), 403, "STATS_FORBIDDEN", "You cannot read these stats");

        profile("VEHICLE_OWNER");
        error(request(today.toString(), today.toString()), 404, "VEHICLE_NOT_FOUND", "Vehicle not found");

        when(vehicles.findVisibleById("user", id)).thenReturn(Optional.of(mock(VehicleSummary.class)));
        error(request(today.toString(), today.minusDays(1).toString()),
                400, "INVALID_STATS_RANGE", "Invalid stats range");

        Instant t1 = today.atStartOfDay(VehicleStatsCalculator.ZONE).toInstant().plusSeconds(60);
        doAnswer(inv -> {
            Consumer<HistoryPoint> c = inv.getArgument(5);
            c.accept(new HistoryPoint(BigDecimal.valueOf(-0.20), BigDecimal.valueOf(-78.50),
                    t1, BigDecimal.valueOf(40), null, true));
            c.accept(new HistoryPoint(BigDecimal.valueOf(-0.20), BigDecimal.valueOf(-78.50),
                    t1.plusSeconds(120), BigDecimal.valueOf(55), null, true));
            return null;
        }).when(history).stream(any(), eq(id), any(), any(), any(), any());
        when(alerts.countByVehiclePerDay(any(), eq(id), any(), any(), any())).thenReturn(Map.of(today, 2));

        request(today.toString(), today.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].date").value(today.toString()))
                .andExpect(jsonPath("$[0].movingMinutes").value(2.0))
                .andExpect(jsonPath("$[0].idleMinutes").value(0.0))
                .andExpect(jsonPath("$[0].maxSpeedKmh").value(55.0))
                .andExpect(jsonPath("$[0].alertCount").value(2))
                .andExpect(jsonPath("$[0].hasPositions").value(true))
                .andExpect(jsonPath("$[0].firstStartAt").value(t1.toString()))
                .andExpect(jsonPath("$[0].lastStopAt").value(t1.plusSeconds(120).toString()));
    }

    private void profile(String role) {
        when(profiles.findBySubject("user")).thenReturn(Optional.of(new UserProfile(UUID.randomUUID(),
                UUID.randomUUID(), "User", role, Plan.FLEET, null, false)));
    }

    private ResultActions request(String from, String to) throws Exception {
        var req = get(url).header("Authorization", "Bearer test").param("to", to);
        if (from != null) {
            req.param("from", from);
        }
        return mvc.perform(req);
    }

    private void error(ResultActions result, int statusCode, String code, String message) throws Exception {
        result.andExpect(status().is(statusCode)).andExpect(content().json(
                "{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}", JsonCompareMode.STRICT));
    }
}
