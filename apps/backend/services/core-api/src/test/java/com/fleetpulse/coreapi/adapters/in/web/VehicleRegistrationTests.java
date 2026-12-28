package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.AccessRecords;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * FTW-116, FTW-192: POST and PUT /api/v1/vehicles against the real PostgreSQL schema.
 * Account A (Fleet, active) already has 3 vehicles, see {@link VehicleFixtures}.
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
    void adminRegistersAVehicleWithoutImeiAsPendingThenAddsImeiViaPutToBecomeInstalled() throws Exception {
        String createdJson = postAs("admin-a", "ACCOUNT_ADMIN",
                vehicle("PBA-1234", "TRUCK", null, "GT06", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plate").value("PBA-1234"))
                .andExpect(jsonPath("$.type").value("TRUCK"))
                .andExpect(jsonPath("$.driverId").doesNotExist())
                .andExpect(jsonPath("$.watch").value(false))
                .andExpect(jsonPath("$.speedLimit").value(70))
                .andExpect(jsonPath("$.device.installationStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

        String id = com.jayway.jsonpath.JsonPath.read(createdJson, "$.id");

        mvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer " + token("admin-a", "ACCOUNT_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.plate == 'PBA-1234')].device.installationStatus").value("PENDING"));

        putAs("admin-a", "ACCOUNT_ADMIN", UUID.fromString(id),
                vehicle("PBA-1234", "CAR", "350000000000099", "GT06", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CAR"))
                .andExpect(jsonPath("$.device.imei").value("350000000000099"))
                .andExpect(jsonPath("$.device.installationStatus").value("INSTALLED"));
    }

    @Test
    void personalAccountWithThreeVehiclesGets402() throws Exception {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "CAR", "350000000000099", "PHONE", null))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT_REACHED"))
                .andExpect(jsonPath("$.details.maxVehicles").value(3));
    }

    @Test
    void paidVehicleLimitRejectsANewVehicleUntilThePaidCountIncreases() throws Exception {
        jdbc.sql("UPDATE account SET phone_vehicles = 3, gps_vehicles = 0 WHERE id = ?")
                .param(fixtures.accountA).update();

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "CAR", null, "PHONE", null))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PLAN_LIMIT_REACHED"))
                .andExpect(jsonPath("$.details.maxVehicles").value(3));

        jdbc.sql("UPDATE account SET phone_vehicles = 4 WHERE id = ?")
                .param(fixtures.accountA).update();

        // The free slot is for a phone: a GPS vehicle costs more.
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "CAR", null, "GT06", null))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.details.maxGpsVehicles").value(0));
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "CAR", null, "PHONE", null))
                .andExpect(status().isCreated());
    }

    @Test
    void samePlateInSameAccountOrDuplicateImeiGets409WhileSamePlateInAnotherAccountIsAccepted() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("A-001", "TRUCK", "350000000000099", "GT06", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_TAKEN"));

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "TRUCK", "350000000000003", "GT06", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMEI_TAKEN"));

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("B-001", "TRUCK", "350000000000099", "GT06", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plate").value("B-001"));
    }

    @Test
    void allPlansAcceptPhoneDevices() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "CAR", null, "PHONE", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.device.type").value("PHONE"));

        jdbc.sql("UPDATE account SET plan = 'BUSINESS' WHERE id = ?").param(fixtures.accountA).update();
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-5678", "BUS", null, "PHONE", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.device.type").value("PHONE"));
    }

    @Test
    void unknownDeviceTypeGets400() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "TRUCK", "350000000000099", "COBAN", null))
                .andExpect(status().isBadRequest());
    }

    @Test
    void driverOfAnotherAccountGets400() throws Exception {
        postAs("admin-b", "ACCOUNT_ADMIN", vehicle("PBA-1234", "TRUCK", "350000000000099", "GT06",
                fixtures.driverA.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_USER"));
    }

    @Test
    void driverWithAVehicleCannotGetAnotherButKeepsTheirOwn() throws Exception {
        String driver = fixtures.driverA.toString();
        jdbc.sql("UPDATE vehicle SET driver_id = NULL WHERE id = ?").param(fixtures.vehicleA3).update();
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "TRUCK", "350000000000099", "GT06", driver))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ONE_VEHICLE_PER_DRIVER"));
        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA2,
                vehicle("A-002", "CAR", "350000000000002", "GT06", driver))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ONE_VEHICLE_PER_DRIVER"));
        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA1,
                vehicle("A-001", "PICKUP", "350000000000001", "PHONE", driver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverId").value(driver));
    }

    @Test
    void missingPlateGets400() throws Exception {
        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("", "TRUCK", "350000000000099", "GT06", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void readOnlyAccountGets403() throws Exception {
        jdbc.sql("UPDATE account SET status = 'READ_ONLY' WHERE id = ?").param(fixtures.accountA).update();

        postAs("admin-a", "ACCOUNT_ADMIN", vehicle("PBA-1234", "TRUCK", "350000000000099", "GT06", null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_READ_ONLY"));
    }

    @Test
    void driverCannotRegisterOrUpdateVehicles() throws Exception {
        postAs("driver-a", "DRIVER", vehicle("PBA-1234", "TRUCK", "350000000000099", "GT06", null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        putAs("driver-a", "DRIVER", fixtures.vehicleA1, vehicle("A-001", "TRUCK", "350000000000001", "PHONE", null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void updatingAnotherAccountsVehicleGets404() throws Exception {
        var before = AccessRecords.read(jdbc);
        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleB1,
                vehicle("B-001", "TRUCK", "350000000000099", "GT06", null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VEHICLE_NOT_FOUND"));
        assertThat(AccessRecords.read(jdbc)).isEqualTo(before);
    }

    @Test
    void updatingVehicleWithDuplicatePlateOrImeiGets409() throws Exception {
        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA1,
                vehicle("A-002", "PICKUP", "350000000000001", "PHONE", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_TAKEN"));

        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA1,
                vehicle("A-001", "PICKUP", "350000000000003", "GT06", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMEI_TAKEN"));
    }

    @Test
    void omittedSettingsKeepTheirValues() throws Exception {
        jdbc.sql("UPDATE vehicle SET watch = TRUE, watch_armed = TRUE, watch_since = NOW(), speed_limit = 85 WHERE id = ?")
                .param(fixtures.vehicleA2).update();

        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA2,
                """
                {"plate":"A-002","type":"PICKUP","model":"D-Max",
                 "device":{"type":"GT06","imei":null}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.watch").value(true))
                .andExpect(jsonPath("$.speedLimit").value(85));
        assertVehicleSettings(fixtures.vehicleA2, true, true, 85);
    }

    @Test
    void switchingToPhoneTurnsWatchOffAndDisarmsIt() throws Exception {
        jdbc.sql("UPDATE vehicle SET watch = TRUE, watch_armed = TRUE, watch_since = NOW(), speed_limit = 90 WHERE id = ?")
                .param(fixtures.vehicleA1).update();

        putAs("admin-a", "ACCOUNT_ADMIN", fixtures.vehicleA1,
                """
                {"plate":"A-001","type":"PICKUP","model":"Hilux",
                 "device":{"type":"PHONE","imei":null}}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.watch").value(false))
                .andExpect(jsonPath("$.speedLimit").value(90));
        assertVehicleSettings(fixtures.vehicleA1, false, false, 90);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PERSONAL", "FLEET", "BUSINESS"})
    void relinkingReplacesThePreviousPhoneAndStoresOnlyTheTokenDigest(String plan) throws Exception {
        jdbc.sql("UPDATE account SET plan = ? WHERE id = ?").params(plan, fixtures.accountA).update();
        var link = post("/api/v1/vehicles/{id}/phone", fixtures.vehicleA1)
                .header("Authorization", "Bearer " + token("driver-a", "DRIVER"));
        var json = new JsonMapper();
        var first = json.readTree(mvc.perform(link).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        var second = json.readTree(mvc.perform(link).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString());
        String credential = second.get("trackerToken").asString();
        assertThat(credential).isNotEqualTo(first.get("trackerToken").asString());
        String imei = second.get("deviceId").asString();
        assertThat(imei).matches("[0-9]{15}");
        assertThat(jdbc.sql("""
                SELECT count(*) FROM gps_device d JOIN phone_tracker_link l ON l.device_id = d.id
                WHERE d.vehicle_id = ? AND d.imei = ? AND d.type = 'PHONE'
                  AND l.linked_by = ? AND l.token_digest = digest(?, 'sha256')
                """).params(fixtures.vehicleA1, imei, fixtures.driverA, credential).query(Integer.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM phone_tracker_link").query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void linkingRequiresLoginVehicleAccessAndAWritableAccount() throws Exception {
        var before = AccessRecords.read(jdbc);
        var link = "/api/v1/vehicles/{id}/phone";
        mvc.perform(post(link, fixtures.vehicleA1)).andExpect(status().isUnauthorized());
        mvc.perform(post(link, fixtures.vehicleA2).header("Authorization", "Bearer " + token("driver-a", "DRIVER")))
                .andExpect(status().isNotFound());
        mvc.perform(post(link, fixtures.vehicleA1).header("Authorization", "Bearer " + token("admin-b", "ACCOUNT_ADMIN")))
                .andExpect(status().isNotFound());
        assertThat(AccessRecords.read(jdbc)).isEqualTo(before);
        jdbc.sql("UPDATE account SET status = 'READ_ONLY' WHERE id = ?").param(fixtures.accountA).update();
        mvc.perform(post(link, fixtures.vehicleA1).header("Authorization", "Bearer " + token("owner-a", "VEHICLE_OWNER")))
                .andExpect(status().isForbidden());
        assertThat(jdbc.sql("SELECT count(*) FROM phone_tracker_link").query(Integer.class).single()).isZero();
    }

    @Test
    void unlinkingRevokesThePhoneLinkAndARepeatedUnlinkReturns204() throws Exception {
        var path = "/api/v1/vehicles/{id}/phone";
        mvc.perform(post(path, fixtures.vehicleA1).header("Authorization", "Bearer " + token("driver-a", "DRIVER")))
                .andExpect(status().isCreated());
        mvc.perform(delete(path, fixtures.vehicleA1).header("Authorization", "Bearer " + token("driver-a", "DRIVER")))
                .andExpect(status().isNoContent());
        assertThat(jdbc.sql("""
                SELECT count(*) FROM phone_tracker_link l JOIN gps_device d ON d.id = l.device_id
                WHERE d.vehicle_id = ? AND l.token_digest IS NULL AND d.type = 'PHONE'
                """).param(fixtures.vehicleA1).query(Integer.class).single()).isEqualTo(1);
        mvc.perform(delete(path, fixtures.vehicleA1).header("Authorization", "Bearer " + token("driver-a", "DRIVER")))
                .andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT count(*) FROM gps_device WHERE vehicle_id = ?").param(fixtures.vehicleA1)
                .query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void unlinkingKeepsAReplacementHardwareDevice() throws Exception {
        var path = "/api/v1/vehicles/{id}/phone";
        String admin = "Bearer " + token("admin-a", "ACCOUNT_ADMIN");
        mvc.perform(delete(path, fixtures.vehicleA2).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mvc.perform(delete(path, fixtures.vehicleA2).header("Authorization", admin))
                .andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT type FROM gps_device WHERE vehicle_id = ?").param(fixtures.vehicleA2)
                .query(String.class).single()).isEqualTo("GT06");
        assertThat(jdbc.sql("SELECT imei FROM gps_device WHERE vehicle_id = ?").param(fixtures.vehicleA2)
                .query(String.class).single()).isEqualTo("350000000000002");
    }

    @Test
    void unlinkingRequiresLoginAndVehicleAccess() throws Exception {
        var before = AccessRecords.read(jdbc);
        var path = "/api/v1/vehicles/{id}/phone";
        mvc.perform(delete(path, fixtures.vehicleA1)).andExpect(status().isUnauthorized());
        mvc.perform(delete(path, fixtures.vehicleA2).header("Authorization", "Bearer " + token("driver-a", "DRIVER")))
                .andExpect(status().isNotFound());
        mvc.perform(delete(path, fixtures.vehicleA1)
                        .header("Authorization", "Bearer " + token("admin-b", "ACCOUNT_ADMIN")))
                .andExpect(status().isNotFound());
        assertThat(AccessRecords.read(jdbc)).isEqualTo(before);
    }

    /** The driver and the owner can both use their phone in the same vehicle, but only one at a time (FTW-344). */
    @Test
    void aPhoneThatWasReplacedCannotUnlinkTheNewOne() throws Exception {
        jdbc.sql("UPDATE user_profile SET also_drives = TRUE WHERE role = 'VEHICLE_OWNER'").update();
        var path = "/api/v1/vehicles/{id}/phone";
        String driver = "Bearer " + token("driver-a", "DRIVER");
        String owner = "Bearer " + token("owner-a", "VEHICLE_OWNER");
        mvc.perform(get(path, fixtures.vehicleA1).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.linkedBy").doesNotExist());
        String old = linkedPhone(driver);
        mvc.perform(get(path, fixtures.vehicleA1).header("Authorization", owner))
                .andExpect(jsonPath("$.linkedBy").value("driver-a"));

        String first = linkedPhone(owner);
        mvc.perform(delete(path, fixtures.vehicleA1).param("deviceId", old).header("Authorization", driver))
                .andExpect(status().isNoContent());
        mvc.perform(delete(path, fixtures.vehicleA1).header("Authorization", driver)).andExpect(status().isNoContent());
        mvc.perform(get(path, fixtures.vehicleA1).header("Authorization", driver))
                .andExpect(jsonPath("$.linkedBy").value("owner-a"));

        String second = linkedPhone(owner);
        mvc.perform(delete(path, fixtures.vehicleA1).param("deviceId", first).header("Authorization", owner))
                .andExpect(status().isNoContent());
        mvc.perform(get(path, fixtures.vehicleA1).header("Authorization", owner))
                .andExpect(jsonPath("$.linkedBy").value("owner-a"));
        mvc.perform(delete(path, fixtures.vehicleA1).param("deviceId", second).header("Authorization", driver))
                .andExpect(status().isNoContent());
        mvc.perform(get(path, fixtures.vehicleA1).header("Authorization", owner))
                .andExpect(jsonPath("$.linkedBy").doesNotExist());
        mvc.perform(get(path, fixtures.vehicleA2).header("Authorization", driver)).andExpect(status().isNotFound());
    }

    private String linkedPhone(String authorization) throws Exception {
        String json = mvc.perform(post("/api/v1/vehicles/{id}/phone", fixtures.vehicleA1).header("Authorization", authorization))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new JsonMapper().readTree(json).get("deviceId").asString();
    }

    private ResultActions postAs(String subject, String role, String body) throws Exception {
        return mvc.perform(post("/api/v1/vehicles")
                .header("Authorization", "Bearer " + token(subject, role))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions putAs(String subject, String role, UUID vehicleId, String body) throws Exception {
        return mvc.perform(put("/api/v1/vehicles/" + vehicleId)
                .header("Authorization", "Bearer " + token(subject, role))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void assertVehicleSettings(UUID vehicleId, boolean watch, boolean armed, int speedLimit) {
        var settings = jdbc.sql("SELECT watch AND watch_since IS NOT NULL AS watch, watch_armed, speed_limit FROM vehicle WHERE id = ?")
                .param(vehicleId)
                .query((rs, rowNum) -> new Object[] {
                    rs.getBoolean("watch"), rs.getBoolean("watch_armed"), rs.getInt("speed_limit")
                }).single();
        assertThat(settings).containsExactly(watch, armed, speedLimit);
    }

    /** A token value per user, decoded by the mock into a JWT with that subject and Keycloak role. */
    private String token(String subject, String role) {
        String value = subject + "-token";
        when(decoder.decode(value)).thenReturn(Jwt.withTokenValue(value).header("alg", "RS256")
                .subject(subject).claim("realm_access", Map.of("roles", List.of(role))).build());
        return value;
    }

    private static String vehicle(String plate, String vehicleType, String imei, String deviceType, String driverId) {
        String driver = driverId == null ? "null" : "\"" + driverId + "\"";
        String imeiJson = imei == null ? "null" : "\"" + imei + "\"";
        return """
                {"plate":"%s","type":"%s","model":"Hino 300","driverId":%s,
                 "device":{"imei":%s,"type":"%s"}}
                """.formatted(plate, vehicleType, driver, imeiJson, deviceType);
    }
}
