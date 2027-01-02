package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:share-links-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VehicleShareLinksTests {

    private static final UUID ACCOUNT_A = UUID.randomUUID();
    private static final UUID ACCOUNT_B = UUID.randomUUID();
    private static final UUID ACCOUNT_RO = UUID.randomUUID();
    private static final UUID DRIVER_OK = UUID.randomUUID();
    private static final UUID DRIVER_NO = UUID.randomUUID();
    private static final UUID VEHICLE_A1 = UUID.randomUUID();
    private static final UUID VEHICLE_B1 = UUID.randomUUID();
    private static final UUID VEHICLE_RO = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private StringRedisTemplate redis;

    @BeforeAll
    void seedDatabase() {
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR, status VARCHAR, phone_vehicles INT, gps_vehicles INT, name VARCHAR)")
                .update();
        jdbc.sql("""
                CREATE TABLE user_profile (id UUID, account_id UUID, keycloak_id VARCHAR,
                                           role VARCHAR, name VARCHAR, phone VARCHAR, can_share_links BOOLEAN,
                                           can_add_trips BOOLEAN, can_share_customer BOOLEAN DEFAULT FALSE,
                                           also_drives BOOLEAN DEFAULT FALSE)
                """).update();
        jdbc.sql("""
                CREATE TABLE vehicle (id UUID, account_id UUID, plate VARCHAR, type VARCHAR, model VARCHAR,
                                      driver_id UUID,
                                      watch BOOLEAN, watch_since TIMESTAMP WITH TIME ZONE, speed_limit SMALLINT,
                                      state VARCHAR DEFAULT 'ACTIVE', archived_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("CREATE TABLE vehicle_owner (vehicle_id UUID, user_id UUID, PRIMARY KEY (vehicle_id, user_id))").update();
        jdbc.sql("CREATE TABLE zone (id UUID, name VARCHAR, radius INT)").update();
        jdbc.sql("""
                CREATE TABLE zone_visit (id UUID, zone_id UUID, vehicle_id UUID, confirmed BOOLEAN,
                                         entered_at TIMESTAMP WITH TIME ZONE, left_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                CREATE TABLE gps_device (vehicle_id UUID, imei VARCHAR, type VARCHAR,
                                         installation_status VARCHAR)
                """).update();
        jdbc.sql("CREATE TABLE trip (id UUID, vehicle_id UUID, status VARCHAR, created_at TIMESTAMP WITH TIME ZONE)").update();
        jdbc.sql("""
                CREATE TABLE trip_route (id UUID, trip_id UUID, customer_id UUID, position INT, status VARCHAR,
                                         planned_geometry VARCHAR, destination VARCHAR, started_at TIMESTAMP WITH TIME ZONE,
                                         arrived_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                CREATE TABLE share_link (id UUID, token VARCHAR, kind VARCHAR, trip_id UUID, vehicle_id UUID,
                                         created_by UUID, expires_at TIMESTAMP WITH TIME ZONE, revoked BOOLEAN, customer_id UUID,
                                         created_at TIMESTAMP WITH TIME ZONE, until_route_id UUID)
                """).update();

        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 25, 0, 'Andinos')").param(ACCOUNT_A).update();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 25, 0, 'Andinos')").param(ACCOUNT_B).update();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'READ_ONLY', 25, 0, 'Andinos')").param(ACCOUNT_RO).update();

        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'admin-a', 'ACCOUNT_ADMIN', 'Admin A', NULL, TRUE, FALSE, FALSE, FALSE)")
                .params(UUID.randomUUID(), ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'driver-ok', 'DRIVER', 'Driver OK', NULL, TRUE, FALSE, FALSE, FALSE)")
                .params(DRIVER_OK, ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'driver-no', 'DRIVER', 'Driver No', NULL, FALSE, FALSE, FALSE, FALSE)")
                .params(DRIVER_NO, ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'admin-ro', 'ACCOUNT_ADMIN', 'Admin RO', NULL, TRUE, FALSE, FALSE, FALSE)")
                .params(UUID.randomUUID(), ACCOUNT_RO).update();

        jdbc.sql("INSERT INTO vehicle (id, account_id, plate, type, model, driver_id, watch, speed_limit) VALUES (?, ?, 'A-001', 'TRUCK', 'Hino', ?, FALSE, NULL)")
                .params(VEHICLE_A1, ACCOUNT_A, DRIVER_OK).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, '111111111111111', 'GT06', 'INSTALLED')")
                .param(VEHICLE_A1).update();

        jdbc.sql("INSERT INTO vehicle (id, account_id, plate, type, model, driver_id, watch, speed_limit) VALUES (?, ?, 'B-001', 'TRUCK', 'Hino', NULL, FALSE, NULL)")
                .params(VEHICLE_B1, ACCOUNT_B).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, '222222222222222', 'GT06', 'INSTALLED')")
                .param(VEHICLE_B1).update();

        jdbc.sql("INSERT INTO vehicle (id, account_id, plate, type, model, driver_id, watch, speed_limit) VALUES (?, ?, 'RO-001', 'TRUCK', 'Hino', NULL, FALSE, NULL)")
                .params(VEHICLE_RO, ACCOUNT_RO).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, '333333333333333', 'GT06', 'INSTALLED')")
                .param(VEHICLE_RO).update();
    }

    @Test
    void adminCreatesListsRevokesAndPublicTrackReturnsGoneAfterRevoke() throws Exception {
        token("admin-token", "admin-a");
        String expiresAt = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString();

        String body = mvc.perform(post("/api/v1/vehicles/" + VEHICLE_A1 + "/share-links")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiresAt\":\"" + expiresAt + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("VEHICLE"))
                .andExpect(jsonPath("$.revoked").value(false))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        String linkId = JsonPath.read(body, "$.id");
        String linkToken = JsonPath.read(body, "$.token");

        mvc.perform(get("/api/v1/vehicles/" + VEHICLE_A1 + "/share-links")
                        .header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + linkId + "' && @.mine==true && @.createdByName=='Admin A')]").exists());

        mvc.perform(delete("/api/v1/vehicles/" + VEHICLE_A1 + "/share-links/" + linkId)
                        .header("Authorization", "Bearer admin-token"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/public/track/" + linkToken))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("LINK_REVOKED"))
                .andExpect(jsonPath("$.live").doesNotExist());
    }

    @Test
    void aLinkUntilTheArrivalNeedsATrip() throws Exception {
        token("driver-ok-token", "driver-ok");
        String links = "/api/v1/vehicles/" + VEHICLE_A1 + "/share-links";
        mvc.perform(post(links).header("Authorization", "Bearer driver-ok-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"untilArrival\":true}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_OPEN_TRIP"));
        mvc.perform(post(links).header("Authorization", "Bearer driver-ok-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_EXPIRY"));

        UUID trip = UUID.randomUUID();
        jdbc.sql("INSERT INTO trip VALUES (?, ?, 'ACTIVE', now())").params(trip, VEHICLE_A1).update();
        jdbc.sql("INSERT INTO trip_route (id, trip_id, position, status, destination) VALUES (?, ?, 0, 'ACTIVE', '{\"name\":\"Quito\",\"lat\":-0.22,\"lon\":-78.5}')")
                .params(UUID.randomUUID(), trip).update();
        mvc.perform(post(links).header("Authorization", "Bearer driver-ok-token")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"untilArrival\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.arrivalPlace").value("Quito"))
                .andExpect(jsonPath("$.mine").value(true));
    }

    @Test
    void driverWithFlagAllowedAndDriverWithoutFlagGets403() throws Exception {
        token("driver-ok-token", "driver-ok");
        token("driver-no-token", "driver-no");
        String expiresAt = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString();

        mvc.perform(post("/api/v1/vehicles/" + VEHICLE_A1 + "/share-links")
                        .header("Authorization", "Bearer driver-ok-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiresAt\":\"" + expiresAt + "\"}"))
                .andExpect(status().isCreated());

        // Assign DRIVER_NO to VEHICLE_A1 momentarily or check another vehicle?
        // Actually DRIVER_NO is not assigned to VEHICLE_A1 -> 404; let's test another vehicle assigned to DRIVER_NO for 403!
        UUID v2 = UUID.randomUUID();
        jdbc.sql("INSERT INTO vehicle (id, account_id, plate, type, model, driver_id, watch, speed_limit) VALUES (?, ?, 'A-002', 'TRUCK', 'Hino', ?, FALSE, NULL)")
                .params(v2, ACCOUNT_A, DRIVER_NO).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, '444444444444444', 'GT06', 'INSTALLED')")
                .param(v2).update();

        mvc.perform(post("/api/v1/vehicles/" + v2 + "/share-links")
                        .header("Authorization", "Bearer driver-no-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiresAt\":\"" + expiresAt + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SHARE_LINKS_NOT_ALLOWED"));
    }

    @Test
    void otherAccountReturns404AndReadOnlyReturns403() throws Exception {
        token("admin-token", "admin-a");
        token("ro-token", "admin-ro");
        String expiresAt = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString();

        var before = jdbc.sql("SELECT * FROM share_link ORDER BY id").query().listOfRows();
        mvc.perform(post("/api/v1/vehicles/" + VEHICLE_B1 + "/share-links")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiresAt\":\"" + expiresAt + "\"}"))
                .andExpect(status().isNotFound());

        assertThat(jdbc.sql("SELECT * FROM share_link ORDER BY id").query().listOfRows()).isEqualTo(before);
        mvc.perform(post("/api/v1/vehicles/" + VEHICLE_RO + "/share-links")
                        .header("Authorization", "Bearer ro-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiresAt\":\"" + expiresAt + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_READ_ONLY"));
    }

    private void token(String value, String subject) {
        when(decoder.decode(value)).thenReturn(Jwt.withTokenValue(value)
                .header("alg", "RS256").subject(subject)
                .claim("realm_access", Map.of("roles", List.of(subject.startsWith("driver") ? "DRIVER" : "ACCOUNT_ADMIN"))).build());
    }
}
