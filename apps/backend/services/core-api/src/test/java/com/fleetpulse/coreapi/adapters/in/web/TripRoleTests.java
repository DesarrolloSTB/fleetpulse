package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageRouteWaysUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageTripsUseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:trip-roles", "fleetpulse.trips.enabled=false"})
@AutoConfigureMockMvc
class TripRoleTests {
    private static final String NAME = "{\"name\":\"By the coast\"}";

    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean ManageTripsUseCase trips;
    @MockitoBean ManageRouteWaysUseCase ways;
    @MockitoBean CheckWriteAccessUseCase access;

    @ParameterizedTest
    @ValueSource(strings = {"ACCOUNT_ADMIN", "DRIVER", "VEHICLE_OWNER"})
    void vehicleRolesCanListTrips(String role) throws Exception {
        token(role);
        when(trips.list("user", null)).thenReturn(List.of());
        mvc.perform(get("/api/v1/trips").header("Authorization", "Bearer token"))
                .andExpect(status().isOk());
        verify(trips).list("user", null);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5001})
    void aLineHasFrom2To5000Points(int points) throws Exception {
        token("ACCOUNT_ADMIN");
        mvc.perform(get("/api/v1/trip-lines").param("tripRouteId", UUID.randomUUID().toString())
                        .param("points", String.valueOf(points)).header("Authorization", "Bearer token"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(trips);
    }

    @ParameterizedTest
    @ValueSource(strings = {"start", "arrive", "end", "routes", "cancel-route"})
    void ownerCannotChangeTrips(String action) throws Exception {
        token("VEHICLE_OWNER");
        when(access.canWrite("user")).thenReturn(true);
        mvc.perform(put("/api/v1/trips/{id}/{action}", UUID.randomUUID(), action)
                        .contentType("application/json").content("{\"routes\":[]}")
                        .header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(trips);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRIVER", "VEHICLE_OWNER"})
    void onlyTheAdminCorrectsATrip(String role) throws Exception {
        token(role);
        when(access.canWrite("user")).thenReturn(true);
        mvc.perform(put("/api/v1/trips/{id}/routes/{route}", UUID.randomUUID(), UUID.randomUUID())
                        .contentType("application/json").content("{}").header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(trips);
    }

    @Test
    void driverCannotEndTheWholeList() throws Exception {
        token("DRIVER");
        when(access.canWrite("user")).thenReturn(true);
        mvc.perform(put("/api/v1/trips/{id}/end", UUID.randomUUID()).header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(trips);
    }

    @Test
    void ownerCannotAddTrips() throws Exception {
        token("VEHICLE_OWNER");
        when(access.canWrite("user")).thenReturn(true);
        mvc.perform(post("/api/v1/trips").contentType("application/json").header("Authorization", "Bearer token")
                        .content("{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\",\"reverse\":false}]}"
                                .formatted(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(trips);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRIVER", "VEHICLE_OWNER"})
    void onlyTheAdminSeesAndChangesTheWays(String role) throws Exception {
        token(role);
        when(access.canWrite("user")).thenReturn(true);
        for (var request : List.of(get("/api/v1/routes/ways"), delete("/api/v1/routes/ways/{id}", UUID.randomUUID()),
                put("/api/v1/routes/ways/{id}", UUID.randomUUID()).contentType("application/json").content(NAME),
                put("/api/v1/routes/{id}/saved", UUID.randomUUID()).contentType("application/json").content(NAME))) {
            mvc.perform(request.header("Authorization", "Bearer token")).andExpect(status().isForbidden());
        }
        verifyNoInteractions(ways);
    }

    @Test
    void theAdminSavesAWayOnlyWithAName() throws Exception {
        token("ACCOUNT_ADMIN");
        when(access.canWrite("user")).thenReturn(true);
        UUID way = UUID.randomUUID();
        for (String body : List.of("{}", "{\"name\":\"  \"}")) save(way, body).andExpect(status().isBadRequest());
        verifyNoInteractions(ways);
        save(way, NAME).andExpect(status().isNoContent());
        verify(ways).save("user", way, "By the coast");
    }

    private ResultActions save(UUID way, String body) throws Exception {
        return mvc.perform(put("/api/v1/routes/ways/{id}", way).contentType("application/json").content(body)
                .header("Authorization", "Bearer token"));
    }

    private void token(String role) {
        when(decoder.decode("token")).thenReturn(Jwt.withTokenValue("token").header("alg", "RS256")
                .subject("user").claim("realm_access", Map.of("roles", List.of(role))).build());
    }
}
