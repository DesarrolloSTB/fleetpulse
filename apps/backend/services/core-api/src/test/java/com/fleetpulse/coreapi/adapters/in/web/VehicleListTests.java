package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.adapters.out.persistence.JdbcVehicleCatalogAdapterTests;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:vehicle-list-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(MockitoExtension.class)
class VehicleListTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private StringRedisTemplate redis;
    @Mock
    private HashOperations<String, String, String> hashes;

    @BeforeAll
    void seedDatabase() {
        JdbcVehicleCatalogAdapterTests.seedVehicles(jdbc);
    }

    @Test
    void returnsVisibleVehiclesWithOptionalLiveState() throws Exception {
        when(decoder.decode("test-token")).thenReturn(Jwt.withTokenValue("test-token")
                .header("alg", "RS256").subject("admin-a")
                .claim("realm_access", Map.of("roles", List.of("ACCOUNT_ADMIN"))).build());
        when(redis.<String, String>opsForHash()).thenReturn(hashes);
        when(hashes.entries(stateKey("A-001"))).thenReturn(Map.of(
                "lat", "-0.224167", "lng", "-78.493333", "speed", "47.2",
                "heading", "180", "last_seen", "2026-01-01T12:00:00Z", "stopped_at", "2026-01-01T12:01:00Z"));
        when(hashes.entries(stateKey("A-002"))).thenReturn(Map.of());

        mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].plate").value("A-001"))
                .andExpect(jsonPath("$[0].device.type").value("PHONE"))
                .andExpect(jsonPath("$[0].live.lon").value(-78.493333))
                .andExpect(jsonPath("$[0].live.speed").value(47.2))
                .andExpect(jsonPath("$[0].live.recordedAt").value("2026-01-01T12:00:00Z"))
                .andExpect(jsonPath("$[0].live.stoppedAt").value("2026-01-01T12:01:00Z"))
                .andExpect(jsonPath("$[0].live.status").value("TRACKING_STOPPED"))
                .andExpect(jsonPath("$[0].live.online").value(false))
                .andExpect(jsonPath("$[0].live.ignition").doesNotHaveJsonPath())
                .andExpect(jsonPath("$[1].plate").value("A-002"))
                .andExpect(jsonPath("$[1].live").doesNotHaveJsonPath());
    }

    @Test
    void rejectsMissingAndInvalidTokens() throws Exception {
        when(decoder.decode("invalid")).thenThrow(new BadJwtException("Invalid token"));

        mvc.perform(get("/api/v1/vehicles")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(redis);
    }

    @Test
    void returnsSingleVisibleVehicleAnd404WhenNotVisible() throws Exception {
        when(decoder.decode("driver-token")).thenReturn(Jwt.withTokenValue("driver-token")
                .header("alg", "RS256").subject("driver-a")
                .claim("realm_access", Map.of("roles", List.of("DRIVER"))).build());
        when(redis.<String, String>opsForHash()).thenReturn(hashes);
        UUID a001 = vehicleId("A-001");
        UUID a002 = vehicleId("A-002");
        when(hashes.entries("vehicle:" + a001 + ":state")).thenReturn(Map.of());

        mvc.perform(get("/api/v1/vehicles/" + a001).header("Authorization", "Bearer driver-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plate").value("A-001"));

        mvc.perform(get("/api/v1/vehicles/" + a002).header("Authorization", "Bearer driver-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VEHICLE_NOT_FOUND"));
    }

    private String stateKey(String plate) {
        return "vehicle:" + vehicleId(plate) + ":state";
    }

    private UUID vehicleId(String plate) {
        return jdbc.sql("SELECT id FROM vehicle WHERE plate = :plate")
                .param("plate", plate).query(UUID.class).single();
    }
}
