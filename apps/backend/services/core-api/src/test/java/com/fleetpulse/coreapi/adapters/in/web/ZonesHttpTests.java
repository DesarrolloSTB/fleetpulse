package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageZonesUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageZonesUseCase.Draft;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:zones", "fleetpulse.alerts.enabled=false",
        "fleetpulse.trips.enabled=false"})
@AutoConfigureMockMvc
class ZonesHttpTests {
    private static final UUID ID = UUID.randomUUID();
    private static final ZoneNotice NIGHT = new ZoneNotice(ZoneNotice.When.LEAVE,
            new ZoneNotice.Hours(LocalTime.of(22, 0), LocalTime.of(5, 0)));
    private static final String BODY = """
            {"name":" North Warehouse ","lat":-0.1,"lon":-78.4,"radius":200,
             "notice":{"when":"LEAVE","hours":{"from":"22:00","until":"05:00"}}}""";

    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean ManageZonesUseCase zones;
    @MockitoBean CheckWriteAccessUseCase access;

    @BeforeEach
    void canWrite() {
        when(access.canWrite("user")).thenReturn(true);
    }

    @Test
    void theAdminMakesAZoneAndReadsIt() throws Exception {
        var zone = new Zone(ID, UUID.randomUUID(), "North Warehouse", -0.1, -78.4, 200, NIGHT, Instant.EPOCH);
        when(zones.create("user", new Draft("North Warehouse", -0.1, -78.4, 200, NIGHT))).thenReturn(zone);
        when(zones.list("user")).thenReturn(List.of(zone));
        send("ACCOUNT_ADMIN", post("/api/v1/zones").content(BODY)).andExpect(status().isCreated())
                .andExpect(content().json("""
                        {"id":"%s","name":"North Warehouse","lat":-0.1,"lon":-78.4,"radius":200,
                         "notice":{"when":"LEAVE","hours":{"from":"22:00","until":"05:00"}}}""".formatted(ID)));
        send("ACCOUNT_ADMIN", get("/api/v1/zones")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(ID.toString()));
    }

    @Test
    void theAdminChangesAndDeletesAZone() throws Exception {
        when(zones.update(eq("user"), eq(ID), any()))
                .thenThrow(new TripRejected(TripRejected.Reason.ZONE_NAME_TAKEN));
        send("ACCOUNT_ADMIN", put("/api/v1/zones/{id}", ID).content(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ZONE_NAME_TAKEN"));
        send("ACCOUNT_ADMIN", delete("/api/v1/zones/{id}", ID)).andExpect(status().isNoContent());
        verify(zones).delete("user", ID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRIVER", "VEHICLE_OWNER"})
    void onlyTheAdminUsesTheZones(String role) throws Exception {
        for (var request : List.of(get("/api/v1/zones"), post("/api/v1/zones").content(BODY),
                put("/api/v1/zones/{id}", ID).content(BODY), delete("/api/v1/zones/{id}", ID))) {
            send(role, request).andExpect(status().isForbidden());
        }
        verifyNoInteractions(zones);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"name\":\" \",\"radius\":200", "\"name\":\"A\",\"radius\":49",
            "\"name\":\"A\",\"radius\":5001", "\"name\":\"A\",\"radius\":200,\"notice\":{\"when\":\"LEAVE\","
            + "\"hours\":{\"from\":\"24:00\",\"until\":\"05:00\"}}"})
    void aZoneWithWrongDataIsNotSaved(String fields) throws Exception {
        send("ACCOUNT_ADMIN", post("/api/v1/zones").content("{\"lat\":0,\"lon\":0,%s}".formatted(fields)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(zones);
    }

    private ResultActions send(String role, MockHttpServletRequestBuilder request) throws Exception {
        when(decoder.decode("token")).thenReturn(Jwt.withTokenValue("token").header("alg", "none").subject("user")
                .claim("realm_access", Map.of("roles", List.of(role))).build());
        return mvc.perform(request.contentType("application/json").header("Authorization", "Bearer token"));
    }
}
