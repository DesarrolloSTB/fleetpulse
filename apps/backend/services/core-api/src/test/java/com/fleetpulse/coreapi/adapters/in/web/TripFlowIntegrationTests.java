package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Customers, saved routes and trips from the API down to the real database (FTW-199). */
@SpringBootTest(properties = "fleetpulse.trips.enabled=false")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class TripFlowIntegrationTests {
    private static final String ROUTE = """
            {"name":"%s","origin":{"name":"Depot","lat":-0.18,"lon":-78.48},
             "destination":{"lat":-0.25,"lon":-78.52},"calculationType":"STRAIGHT_LINE"}
            """;

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    @Container @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
    }

    @Test
    void customerIsCreatedChangedAndDeleted() throws Exception {
        UUID id = created("/api/v1/customers", "{\"name\":\"Client\",\"email\":\"client@example.invalid\"}");
        admin(post("/api/v1/customers"), "{\"name\":\"Client\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NAME_TAKEN"));
        admin(put("/api/v1/customers/{id}", id), "{\"name\":\"New name\"}").andExpect(status().isOk());
        admin(get("/api/v1/customers"), "").andExpect(jsonPath("$[0].name").value("New name"));
        admin(delete("/api/v1/customers/{id}", id), "").andExpect(status().isNoContent());
        admin(delete("/api/v1/customers/{id}", id), "").andExpect(status().isNotFound());
    }

    @Test
    void rejectsNullCharacterInCustomerJsonWithoutTouchingDatabase() throws Exception {
        admin(post("/api/v1/customers"), "{\"name\":\"Bad\\u0000Customer\",\"email\":\"bad@example.invalid\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Check the request fields"));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM customer").query(Integer.class).single()).isZero();
    }

    @Test
    void rejectsNullCharacterInRouteJsonWithoutTouchingDatabase() throws Exception {
        admin(post("/api/v1/routes"), ROUTE.formatted("North\\u0000Route"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Check the request fields"));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM saved_route").query(Integer.class).single()).isZero();
    }

    @Test
    void keepsAccentsEmojiAndLineBreakInSavedText() throws Exception {
        String expected = "Caf\u00e9 \uD83D\uDE9A\nLine 2";
        UUID id = created("/api/v1/customers", "{\"name\":\"Caf\\u00e9 \\uD83D\\uDE9A\\nLine 2\"}");
        admin(get("/api/v1/customers"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].name").value(expected));
    }

    @Test
    void routeIsCalculatedSavedChangedAndDeleted() throws Exception {
        admin(post("/api/v1/routes/calculate"), ROUTE.formatted("-")).andExpect(status().isOk())
                .andExpect(jsonPath("$.geometry.coordinates[0][0]").value(-78.48));
        UUID id = created("/api/v1/routes", ROUTE.formatted("North"));
        admin(put("/api/v1/routes/{id}", id), ROUTE.formatted("South")).andExpect(status().isOk());
        admin(get("/api/v1/routes"), "").andExpect(jsonPath("$[0].name").value("South"))
                .andExpect(jsonPath("$[0].origin.name").value("Depot"))
                .andExpect(jsonPath("$[0].geometry.coordinates[1][1]").value(-0.25));
        admin(delete("/api/v1/routes/{id}", id), "").andExpect(status().isNoContent());
        admin(put("/api/v1/routes/{id}", id), ROUTE.formatted("Gone")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ROUTE_NOT_FOUND"));
    }

    @Test
    void tripIsPlannedStartedArrivedAndEnded() throws Exception {
        UUID customer = created("/api/v1/customers", "{\"name\":\"Client\"}");
        UUID route = created("/api/v1/routes", ROUTE.formatted("North"));
        String first = "{\"routeId\":\"%s\",\"customerId\":\"%s\",\"reverse\":false}".formatted(route, customer);
        String second = "{\"routeId\":\"%s\",\"reverse\":true}".formatted(route);
        String plan = "{\"vehicleId\":\"%s\",\"routes\":[%s]}";
        admin(post("/api/v1/trips"), plan.formatted(fixtures.vehicleA1, "")).andExpect(status().isBadRequest());
        UUID trip = created("/api/v1/trips", plan.formatted(fixtures.vehicleA1, first + "," + second));
        String path = "/api/v1/trips/" + trip;
        admin(delete("/api/v1/routes/{id}", route), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROUTE_IN_USE"));
        driver(put(path + "/arrive")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRIP_STATUS"));
        driver(put(path + "/start")).andExpect(jsonPath("$.routes[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.routes[0].driverName").value("driver-a"));
        driver(put(path + "/arrive")).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.routes[0].arrivedFar").value(true));
        admin(put(path + "/routes"), "{\"routes\":[%s,%s]}".formatted(second, first))
                .andExpect(jsonPath("$.routes.length()").value(3));
        driver(put(path + "/start")).andExpect(jsonPath("$.routes[1].reversed").value(true));
        String seen = JsonPath.read(driver(get(path)).andReturn().getResponse().getContentAsString(), "$.routes[0].id");
        admin(put(path + "/cancel-route").param("tripRouteId", seen), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRIP_STATUS"));
        driver(put(path + "/arrive").param("tripRouteId", seen)).andExpect(status().isConflict());
        driver(get(path)).andExpect(jsonPath("$.routes[1].status").value("ACTIVE"));
        admin(put(path + "/cancel-route"), "").andExpect(jsonPath("$.routes[1].status").value("CANCELED"));
        driver(put(path + "/start")).andExpect(jsonPath("$.routes[2].status").value("ACTIVE"));
        String last = JsonPath.read(driver(get(path)).andReturn().getResponse().getContentAsString(), "$.routes[2].id");
        driver(put(path + "/arrive").param("tripRouteId", last)).andExpect(jsonPath("$.status").value("ARRIVED"));
        driver(get("/api/v1/trips/{id}/share", trip)).andExpect(status().isForbidden());
        jdbc.sql("UPDATE user_profile SET can_share_customer = TRUE WHERE keycloak_id = 'driver-a'").update();
        driver(get("/api/v1/trips/{id}/share", trip)).andExpect(jsonPath("$.length()").value(1));
        admin(get("/api/v1/trips/{id}/share", trip), "").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].kind").value("TRIP"));
        admin(put("/api/v1/trips/{id}/end", trip), "").andExpect(jsonPath("$.status").value("ENDED"));
        driver(get("/api/v1/trips/{id}", trip)).andExpect(jsonPath("$.vehiclePlate").value("A-001"));
        jdbc.sql("UPDATE trip_route SET distance_km = 12.5, moving_minutes = 0 WHERE position = 1").update();
        admin(get("/api/v1/trips"), "").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].routes[0].distanceKm").value(12.5))
                .andExpect(jsonPath("$[0].routes[0].stoppedMinutes").isNumber())
                .andExpect(jsonPath("$[0].routes[2].distanceKm").doesNotExist());
        admin(delete("/api/v1/customers/{id}", customer), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CUSTOMER_HAS_TRIPS"));
    }

    @Test
    void aRouteForOneTripIsNotInTheListAndAWaitingTripKeepsItsPlace() throws Exception {
        UUID once = created("/api/v1/routes", ROUTE.formatted("Once").replaceFirst("\\{", "{\"listed\":false,"));
        admin(get("/api/v1/routes"), "").andExpect(jsonPath("$.length()").value(0));
        String plan = "{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\"}]}".formatted(fixtures.vehicleA1, once);
        UUID trip = created("/api/v1/trips", plan);
        assertThat(created("/api/v1/trips", plan)).isEqualTo(trip);
        String path = "/api/v1/trips/" + trip;
        String json = admin(get(path), "").andReturn().getResponse().getContentAsString();
        String first = JsonPath.read(json, "$.routes[0].id");
        String second = JsonPath.read(json, "$.routes[1].id");
        String order = "{\"routes\":[{\"tripRouteId\":\"%s\"},{\"tripRouteId\":\"%s\"}]}".formatted(second, first);
        admin(put(path + "/routes"), order).andExpect(jsonPath("$.routes[0].id").value(second));
        driver(get("/api/v1/trip-lines").param("tripRouteId", first, second)).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].geometry.coordinates.length()").value(2));
        driver(put(path + "/start")).andExpect(jsonPath("$.routes[0].status").value("ACTIVE"));
        admin(put(path + "/routes"), order).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRIP_STATUS"));
        admin(put(path + "/cancel-route").param("tripRouteId", first), "")
                .andExpect(jsonPath("$.routes[1].status").value("CANCELED")).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void theAdminKeepsTheRouteOfOneTripWithItsPath() throws Exception {
        String once = "{\"listed\":false,";
        UUID route = created("/api/v1/routes", ROUTE.formatted("Once").replaceFirst("\\{", once));
        created("/api/v1/routes", ROUTE.formatted("Never used").replaceFirst("\\{", once));
        UUID trip = created("/api/v1/trips", "{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\"}]}".formatted(fixtures.vehicleA1, route));
        admin(get("/api/v1/routes").param("listed", "false"), "").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Once")).andExpect(jsonPath("$[0].trips").value(1))
                .andExpect(jsonPath("$[0].lastUsedAt").doesNotExist());
        driver(put("/api/v1/trips/" + trip + "/start")).andExpect(status().isOk());

        admin(put("/api/v1/routes/{id}/saved", route), "{\"name\":\"By the river\"}").andExpect(status().isNoContent());

        admin(get("/api/v1/routes").param("listed", "false"), "").andExpect(jsonPath("$.length()").value(0));
        admin(get("/api/v1/routes"), "").andExpect(jsonPath("$[0].name").value("By the river"))
                .andExpect(jsonPath("$[0].id").value(route.toString())).andExpect(jsonPath("$[0].trips").value(1))
                .andExpect(jsonPath("$[0].lastUsedAt").exists()).andExpect(jsonPath("$[0].geometry.coordinates.length()").value(2));
        admin(put("/api/v1/routes/{id}/saved", UUID.randomUUID()), "{\"name\":\"X\"}").andExpect(status().isNotFound());
        admin(put("/api/v1/routes/{id}/saved", route), "{\"name\":\" \"}").andExpect(status().isBadRequest());
    }

    @Test
    void theAdminCorrectsTheTripOfADriver() throws Exception {
        UUID wrong = created("/api/v1/routes", ROUTE.formatted("Wrong"));
        UUID right = created("/api/v1/routes", ROUTE.formatted("Right").replace("-0.25", "-0.35"));
        UUID one = created("/api/v1/customers", "{\"name\":\"One\"}");
        UUID two = created("/api/v1/customers", "{\"name\":\"Two\"}");
        String path = "/api/v1/trips/" + created("/api/v1/trips", "{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\",\"customerId\":\"%s\"}]}"
                .formatted(fixtures.vehicleA1, wrong, one));
        String id = JsonPath.read(driver(put(path + "/start")).andReturn().getResponse().getContentAsString(), "$.routes[0].id");
        jdbc.sql("UPDATE trip_route SET reached_road = TRUE").update();
        jdbc.sql("INSERT INTO route_way (route_id, trip_route_id, geometry, distance_km) SELECT saved_route_id, id, planned_geometry, 9 FROM trip_route").update();
        String body = "{\"routeId\":\"%s\",\"reverse\":true,\"customerId\":\"%s\"}".formatted(right, two);
        driver(put(path + "/routes/" + id), body).andExpect(status().isForbidden());

        admin(put(path + "/routes/" + id), body).andExpect(status().isOk())
                .andExpect(jsonPath("$.routes[0].id").value(id)).andExpect(jsonPath("$.routes[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.routes[0].origin.lat").value(-0.35)).andExpect(jsonPath("$.routes[0].reversed").value(true))
                .andExpect(jsonPath("$.routes[0].customerName").value("Two"));
        driver(get("/api/v1/trip-lines").param("tripRouteId", id)).andExpect(jsonPath("$[0].geometry.coordinates[0][1]").value(-0.35));
        admin(get(path + "/share"), "").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].customerName").value("Two"));
        assertThat(jdbc.sql("SELECT reached_road FROM trip_route").query(Boolean.class).single()).isFalse();
        assertThat(jdbc.sql("SELECT count(*) FROM route_way").query(Long.class).single()).isZero();
        String old = jdbc.sql("SELECT token FROM share_link WHERE customer_id = ?").param(one).query(String.class).single();
        mvc.perform(get("/api/public/track/{token}", old)).andExpect(status().isGone());

        admin(put(path + "/routes/" + id), "{}").andExpect(jsonPath("$.routes[0].customerId").doesNotExist())
                .andExpect(jsonPath("$.routes[0].origin.lat").value(-0.35));
        admin(put(path + "/routes/" + UUID.randomUUID()), "{}").andExpect(status().isConflict());
        admin(put(path + "/routes/" + id), "{\"routeId\":\"%s\"}".formatted(UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void driverAddsATripOnlyWhenTheAdminAllowsIt() throws Exception {
        UUID route = created("/api/v1/routes", ROUTE.formatted("North"));
        String plan = "{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\",\"reverse\":false%s}]}";
        String own = plan.formatted(fixtures.vehicleA1, route, "");
        driver(post("/api/v1/trips"), own).andExpect(status().isForbidden());
        driver(get("/api/v1/routes")).andExpect(status().isForbidden());
        driver(post("/api/v1/routes"), ROUTE.formatted("Mine")).andExpect(status().isForbidden());

        jdbc.sql("UPDATE user_profile SET can_add_trips = TRUE WHERE keycloak_id = 'driver-a'").update();
        driver(get("/api/v1/routes")).andExpect(jsonPath("$[0].name").value("North"));
        driver(post("/api/v1/routes"), ROUTE.formatted("Mine")).andExpect(status().isCreated());
        admin(get("/api/v1/routes"), "").andExpect(jsonPath("$.length()").value(1));
        driver(post("/api/v1/trips"), own).andExpect(status().isCreated())
                .andExpect(jsonPath("$.routes[0].addedBy").value("driver-a"));
        admin(post("/api/v1/trips"), own).andExpect(jsonPath("$.routes[1].addedBy").doesNotExist());

        UUID customer = created("/api/v1/customers", "{\"name\":\"Client\"}");
        String other = plan.formatted(fixtures.vehicleA2, route, "");
        driver(post("/api/v1/trips"), other).andExpect(status().isNotFound());
        driver(post("/api/v1/trips"), plan.formatted(fixtures.vehicleA1, route, ",\"customerId\":\"" + customer + "\""))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverOrdersAndCancelsTripsOnlyWhenTheAdminAllowsIt() throws Exception {
        UUID route = created("/api/v1/routes", ROUTE.formatted("North"));
        UUID customer = created("/api/v1/customers", "{\"name\":\"Client\"}");
        String plan = "{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\",\"customerId\":\"%s\"},{\"routeId\":\"%2$s\"}]}";
        String path = "/api/v1/trips/" + created("/api/v1/trips", plan.formatted(fixtures.vehicleA1, route, customer));
        String other = "/api/v1/trips/" + created("/api/v1/trips", plan.formatted(fixtures.vehicleA2, route, customer));
        String json = admin(get(path), "").andReturn().getResponse().getContentAsString();
        String first = JsonPath.read(json, "$.routes[0].id");
        String second = JsonPath.read(json, "$.routes[1].id");
        String order = "{\"routes\":[{\"tripRouteId\":\"%s\"},{\"tripRouteId\":\"%s\"}]}".formatted(second, first);
        driver(put(path + "/routes"), order).andExpect(status().isForbidden());
        driver(put(path + "/cancel-route").param("tripRouteId", first)).andExpect(status().isForbidden());

        jdbc.sql("UPDATE user_profile SET can_add_trips = TRUE WHERE keycloak_id = 'driver-a'").update();
        driver(put(path + "/routes"), order).andExpect(jsonPath("$.routes[0].id").value(second))
                .andExpect(jsonPath("$.routes[1].customerName").value("Client"));
        driver(put(path + "/cancel-route").param("tripRouteId", second))
                .andExpect(jsonPath("$.routes[0].status").value("CANCELED")).andExpect(jsonPath("$.status").value("PLANNED"));
        String withCustomer = "{\"routes\":[{\"routeId\":\"%s\",\"customerId\":\"%s\"}]}".formatted(route, customer);
        driver(put(path + "/routes"), withCustomer).andExpect(status().isForbidden());
        driver(put(path + "/end")).andExpect(status().isForbidden());

        driver(put(other + "/routes"), order).andExpect(status().isNotFound());
        driver(put(other + "/cancel-route")).andExpect(status().isNotFound());
    }

    @Test
    void theLinkGoesToTheEmailOfTheCustomer() throws Exception {
        UUID ana = created("/api/v1/customers", "{\"name\":\"Ana\",\"email\":\"ana@example.invalid\"}");
        UUID luis = created("/api/v1/customers", "{\"name\":\"Luis\"}");
        UUID route = created("/api/v1/routes", ROUTE.formatted("North"));
        String plan = "{\"vehicleId\":\"%s\",\"routes\":[{\"routeId\":\"%s\",\"customerId\":\"%s\"},{\"routeId\":\"%2$s\",\"customerId\":\"%s\"}]}";
        String path = "/api/v1/trips/" + created("/api/v1/trips", plan.formatted(fixtures.vehicleA1, route, ana, luis));
        String json = admin(get(path), "").andReturn().getResponse().getContentAsString();
        String toAna = JsonPath.read(json, "$.routes[0].id");
        String toLuis = JsonPath.read(json, "$.routes[1].id");
        admin(get(path + "/share"), "").andExpect(jsonPath("$[0].customerHasEmail").value(true))
                .andExpect(jsonPath("$[1].customerHasEmail").value(false));

        admin(email(path, toLuis), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CUSTOMER_WITHOUT_EMAIL"));
        admin(email(path, UUID.randomUUID().toString()), "").andExpect(status().isNotFound());
        driver(email(path, toAna)).andExpect(status().isForbidden());
        jdbc.sql("UPDATE user_profile SET can_share_customer = TRUE WHERE keycloak_id = 'driver-a'").update();
        driver(email(path, toAna)).andExpect(status().isNoContent());
        admin(email(path, toAna), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_JUST_SENT"));

        admin(put(path + "/cancel-route").param("tripRouteId", toAna), "").andExpect(status().isOk());
        admin(email(path, toAna), "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRIP_STATUS"));
        jdbc.sql("UPDATE account SET status = 'READ_ONLY' WHERE id = ?").param(fixtures.accountA).update();
        admin(email(path, toLuis), "").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_READ_ONLY"));
    }

    private static MockHttpServletRequestBuilder email(String path, String tripRoute) {
        return post(path + "/share/email").param("tripRouteId", tripRoute);
    }

    private UUID created(String path, String body) throws Exception {
        String json = admin(post(path), body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private ResultActions admin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return as("admin-a", "ACCOUNT_ADMIN", request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions driver(MockHttpServletRequestBuilder request) throws Exception {
        return as("driver-a", "DRIVER", request);
    }

    private ResultActions driver(MockHttpServletRequestBuilder request, String body) throws Exception {
        return driver(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions as(String subject, String role, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(jwt().jwt(token -> token.subject(subject))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
