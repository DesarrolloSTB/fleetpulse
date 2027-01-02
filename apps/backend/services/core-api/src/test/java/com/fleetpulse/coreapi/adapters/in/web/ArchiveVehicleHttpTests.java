package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.usecase.ArchiveVehicleUseCase;
import com.fleetpulse.coreapi.application.usecase.ArchiveVehicleUseCase.VehicleHasTripsException;
import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import com.fleetpulse.coreapi.application.usecase.ListVisibleVehiclesUseCase;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:archive-http-test")
@AutoConfigureMockMvc
class ArchiveVehicleHttpTests {
    private static final UUID VEHICLE_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @MockitoBean(name = "redisChannels")
    private org.springframework.data.redis.listener.RedisMessageListenerContainer redis;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private ArchiveVehicleUseCase archiveVehicle;
    @MockitoBean
    private ListVisibleVehiclesUseCase listVisibleVehicles;
    @MockitoBean
    private CheckWriteAccessUseCase writeAccess;

    @Test
    void enforcesRolesAndMapsArchiveRestoreAndStateFilter() throws Exception {
        when(writeAccess.canWrite(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        mvc.perform(delete("/api/v1/vehicles/{id}", VEHICLE_ID)).andExpect(status().isUnauthorized());

        stubRole("DRIVER");
        mvc.perform(delete("/api/v1/vehicles/{id}", VEHICLE_ID).header("Authorization", "Bearer tok-DRIVER"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/vehicles/{id}/restore", VEHICLE_ID).header("Authorization", "Bearer tok-DRIVER"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/vehicles").param("state", "ARCHIVED").header("Authorization", "Bearer tok-DRIVER"))
                .andExpect(status().isForbidden());

        stubRole("VEHICLE_OWNER");
        mvc.perform(get("/api/v1/vehicles").param("state", "ARCHIVED").header("Authorization", "Bearer tok-VEHICLE_OWNER"))
                .andExpect(status().isForbidden());

        stubRole("ACCOUNT_ADMIN");
        mvc.perform(delete("/api/v1/vehicles/{id}", VEHICLE_ID).header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isNoContent());

        doThrow(new VehicleHasTripsException()).when(archiveVehicle).archive("sub-ACCOUNT_ADMIN", VEHICLE_ID);
        mvc.perform(delete("/api/v1/vehicles/{id}", VEHICLE_ID).header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VEHICLE_HAS_TRIPS"));

        doThrow(new VehicleRegistrationRejected(Reason.VEHICLE_HAS_SOS))
                .when(archiveVehicle).archive("sub-ACCOUNT_ADMIN", VEHICLE_ID);
        mvc.perform(delete("/api/v1/vehicles/{id}", VEHICLE_ID).header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VEHICLE_HAS_SOS"));

        doThrow(new VehicleRegistrationRejected(Reason.VEHICLE_NOT_FOUND))
                .when(archiveVehicle).archive("sub-ACCOUNT_ADMIN", VEHICLE_ID);
        mvc.perform(delete("/api/v1/vehicles/{id}", VEHICLE_ID).header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isNotFound());

        var archived = new VehicleSummary(VEHICLE_ID, "A-001", VehicleType.TRUCK, "Hino",
                null, null, null, List.of(), new GpsDeviceInfo(null, "GT06", "PENDING"),
                null, 70, VehicleState.ARCHIVED, Instant.parse("2026-12-24T10:00:00Z"), null);
        when(listVisibleVehicles.execute("sub-ACCOUNT_ADMIN", VehicleState.ARCHIVED))
                .thenReturn(List.of(new VehicleWithLiveState(archived, null)));
        mvc.perform(get("/api/v1/vehicles").param("state", "ARCHIVED").header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("ARCHIVED"));

        var restored = new VehicleSummary(VEHICLE_ID, "A-001", VehicleType.TRUCK, "Hino",
                null, null, null, List.of(), new GpsDeviceInfo(null, "GT06", "PENDING"),
                null, 70, VehicleState.ACTIVE, null, null);
        when(archiveVehicle.restore("sub-ACCOUNT_ADMIN", VEHICLE_ID)).thenReturn(restored);
        mvc.perform(post("/api/v1/vehicles/{id}/restore", VEHICLE_ID).header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"));

        when(archiveVehicle.restore("sub-ACCOUNT_ADMIN", VEHICLE_ID))
                .thenThrow(new VehicleRegistrationRejected(Reason.PLAN_LIMIT_REACHED, Map.of("maxVehicles", 2)));
        mvc.perform(post("/api/v1/vehicles/{id}/restore", VEHICLE_ID).header("Authorization", "Bearer tok-ACCOUNT_ADMIN"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT_REACHED"));
    }

    private void stubRole(String role) {
        when(decoder.decode("tok-" + role)).thenReturn(Jwt.withTokenValue("tok-" + role)
                .subject("sub-" + role)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .header("alg", "RS256")
                .build());
    }
}
