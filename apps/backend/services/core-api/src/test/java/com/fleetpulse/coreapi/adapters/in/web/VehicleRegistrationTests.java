package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * FTW-116: POST /api/v1/vehicles against the real PostgreSQL schema. Account A (Fleet, active)
 * already has 3 vehicles, see {@link VehicleFixtures}. Only Keycloak is replaced by a mock decoder.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class VehicleRegistrationTests {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = FleetPulseContainers.mongo();

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;

    private VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
    }

    @Test
    void adminRegistersAGt06VehicleAndSeesItInTheList() throws Exception {
        String body = vehicle("PBA-1234", "350000000000099", "GT06", fixtures.driverA.toString());

        postAs("admin-a", "ACCOUNT_ADMIN", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plate").value("PBA-1234"))
                .andExpect(jsonPath("$.driverId").value(fixtures.driverA.toString()))
                .andExpect(jsonPath("$.device.installationStatus").value("PENDING"));

        mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer " + token("admin-a", "ACCOUNT_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.plate == 'PBA-1234')].device.type").value("GT06"));
    }

    @Test
    void personalAccountWithThreeVehiclesGets402() throws Exception {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "350000000000099", "PHONE", null))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT_REACHED"))
                .andExpect(jsonPath("$.details.maxVehicles").value(3));
    }

    @Test
    void takenPlateOrImeiGets409() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("B-001", "350000000000099", "GT06", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_TAKEN"));
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "350000000000003", "GT06", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMEI_TAKEN"));
    }

    @Test
    void fleetAccountWithAPhoneAsDeviceGets400() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "350000000000099", "PHONE", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DEVICE_NOT_ALLOWED"));
    }

    @Test
    void unknownDeviceTypeGets400() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "350000000000099", "COBAN", null))
                .andExpect(status().isBadRequest());
    }

    @Test
    void driverOfAnotherAccountGets400() throws Exception {
        postAs("admin-b", "ACCOUNT_ADMIN", vehicle("PBA-1234", "350000000000099", "GT06", fixtures.driverA.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_USER"));
    }

    @Test
    void missingPlateGets400() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("", "350000000000099", "GT06", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void readOnlyAccountGets403() throws Exception {
        jdbc.sql("UPDATE account SET status = 'READ_ONLY' WHERE id = ?").param(fixtures.accountA).update();

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "350000000000099", "GT06", null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_READ_ONLY"));
    }

    @Test
    void driverCannotRegisterVehicles() throws Exception {
        postAs("driver-a", "DRIVER", vehicle("PBA-1234", "350000000000099", "GT06", null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private ResultActions postAs(String subject, String role, String body) throws Exception {
        return mvc.perform(post("/api/v1/vehicles")
                .header("Authorization", "Bearer " + token(subject, role))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** A token value per user, decoded by the mock into a JWT with that subject and Keycloak role. */
    private String token(String subject, String role) {
        String value = subject + "-token";
        when(decoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg", "RS256")
                .subject(subject).claim("realm_access", Map.of("roles", List.of(role))).build());
        return value;
    }

    private static String vehicle(String plate, String imei, String type, String driverId) {
        String driver = driverId == null ? "null" : "\"" + driverId + "\"";
        return """
                {"plate":"%s","model":"Hino 300","driverId":%s,
                 "device":{"imei":"%s","type":"%s","ownership":"BOUGHT"}}
                """.formatted(plate, driver, imei, type);
    }
}
