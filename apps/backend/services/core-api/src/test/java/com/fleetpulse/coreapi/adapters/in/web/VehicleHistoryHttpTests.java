package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fleetpulse.coreapi.application.port.out.*;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.time.*;
import static java.time.temporal.ChronoUnit.MILLIS;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:history")
@AutoConfigureMockMvc
class VehicleHistoryHttpTests {
    @Autowired MockMvc mvc;
    @MockitoBean(name = "redisChannels") org.springframework.data.redis.listener.RedisMessageListenerContainer redis;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean UserProfilePort profiles;
    @MockitoBean VehicleCatalogPort vehicles;
    @MockitoBean VehicleHistoryPort history;
    private final UUID id = UUID.randomUUID();
    private final String url = "/api/v1/vehicles/" + id + "/history";
    private final OffsetDateTime to = OffsetDateTime.now(ZoneOffset.ofHours(-5)).minusMinutes(1);
    private final String from = to.minusHours(1).toString();

    @Test
    void securityBindingAndAccessErrors() throws Exception {
        error(mvc.perform(get(url)), 401, "UNAUTHORIZED", "A valid bearer token is required");
        when(decoder.decode("bad")).thenThrow(new BadJwtException("Invalid token"));
        error(mvc.perform(get(url).header("Authorization", "Bearer bad")), 401, "UNAUTHORIZED", "A valid bearer token is required");
        when(decoder.decode("test")).thenReturn(Jwt.withTokenValue("test").subject("user")
                .claim("realm_access", Map.of("roles", List.of("ACCOUNT_ADMIN"))).header("alg", "RS256").build());
        error(request(null), 400, "INVALID_HISTORY_RANGE", "Invalid history range");
        error(request("bad"), 400, "INVALID_HISTORY_RANGE", "Invalid history range");
        error(request(to.toLocalDateTime().toString()), 400, "INVALID_HISTORY_RANGE", "Invalid history range");
        error(request(from), 403, "NO_ACCOUNT", "You cannot read this history");
        profile("DRIVER");
        error(request(from), 403, "HISTORY_FORBIDDEN", "You cannot read this history");
        profile("ACCOUNT_ADMIN");
        error(request(from), 404, "VEHICLE_NOT_FOUND", "Vehicle not found");
        when(vehicles.findVisibleById("user", id)).thenReturn(Optional.of(mock(VehicleSummary.class)));
        request(from).andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(history).read(any(), eq(id), eq(to.minusHours(1).toInstant()
                .truncatedTo(MILLIS)), eq(to.toInstant().truncatedTo(MILLIS)), any(), eq(10001));
        when(history.read(any(), eq(id), any(), any(), any(), eq(10001))).thenReturn(Collections.nCopies(10001, null));
        error(request(from), 400, "HISTORY_RANGE_TOO_LARGE", "Split the interval");
    }

    private void profile(String role) {
        when(profiles.findBySubject("user")).thenReturn(Optional.of(new UserProfile(UUID.randomUUID(),
                UUID.randomUUID(), "User", role, Plan.FLEET, null, false)));
    }

    private ResultActions request(String start) throws Exception {
        var request = get(url).header("Authorization", "Bearer test").param("to", to.toString());
        if (start != null) request.param("from", start);
        return mvc.perform(request);
    }

    private void error(ResultActions result, int statusCode, String code, String message) throws Exception {
        result.andExpect(status().is(statusCode)).andExpect(content().json(
                "{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}", JsonCompareMode.STRICT));
    }
}
