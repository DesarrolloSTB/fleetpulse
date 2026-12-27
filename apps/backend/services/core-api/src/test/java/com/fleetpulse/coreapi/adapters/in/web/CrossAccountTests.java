package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.support.AccessRecords;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.method.HandlerMethod;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class CrossAccountTests {
    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    @Autowired JdbcClient jdbc;
    @Autowired MockMvc mvc;
    @MockitoBean IdentityProviderPort identity;

    @ParameterizedTest
    @CsvSource({"admin-a,ACCOUNT_ADMIN", "owner-a,VEHICLE_OWNER", "driver-a,DRIVER"})
    void foreignIdsAreInaccessible(String subject, String role) throws Exception {
        var f = VehicleFixtures.seed(jdbc);
        var caller = jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
        String vehicle = "/api/v1/vehicles/" + f.vehicleB1;
        String links = vehicle + "/share-links";
        UUID link = jdbc.sql("""
                INSERT INTO share_link (vehicle_id, token, kind, expires_at)
                VALUES (?, 'foreign-link', 'VEHICLE', now() + interval '1 hour') RETURNING id
                """).param(f.vehicleB1).query(UUID.class).single();
        jdbc.sql("UPDATE gps_device SET type = 'PHONE' WHERE vehicle_id = ?").param(f.vehicleB1).update();
        jdbc.sql("""
                INSERT INTO phone_tracker_link (device_id, linked_by, token_digest)
                SELECT id, ?, decode(repeat('ab', 32), 'hex') FROM gps_device WHERE vehicle_id = ?
                """).params(f.adminB, f.vehicleB1).update();
        var before = AccessRecords.read(jdbc);
        Instant now = Instant.now();
        denied(caller, get(vehicle));
        denied(caller, get(vehicle + "/history").param("from", now.minusSeconds(600).toString())
                .param("to", now.toString()));
        denied(caller, get(links));
        denied(caller, delete(links + "/" + link));
        // Existing HTTP tests cover the admin cases below.
        if (!role.equals("ACCOUNT_ADMIN")) {
            denied(caller, post(vehicle + "/phone"));
            denied(caller, delete(vehicle + "/phone"));
            denied(caller, get(vehicle + "/phone"));
            denied(caller, post(links).content("{\"expiresAt\":\"" + now.plusSeconds(3600) + "\"}"));
            denied(caller, put(vehicle).content("""
                    {"plate":"changed","type":"CAR","model":"test","device":{"type":"PHONE"}}
                    """));
            String user = "/api/v1/users/" + f.adminB;
            denied(caller, get(user));
            denied(caller, put(user).content("""
                    {"name":"Changed","role":"DRIVER","email":"changed@example.org"}
                    """));
            denied(caller, delete(user));
            denied(caller, post(user + "/reset-password"));
        }
        assertThat(AccessRecords.read(jdbc)).isEqualTo(before);
        verifyNoInteractions(identity);
    }

    private void denied(RequestPostProcessor caller, MockHttpServletRequestBuilder request) throws Exception {
        var result = mvc.perform(request.with(caller).contentType("application/json")).andReturn();
        assertThat(result.getHandler()).isInstanceOf(HandlerMethod.class);
        assertThat(result.getResponse().getStatus()).isIn(403, 404);
    }
}
