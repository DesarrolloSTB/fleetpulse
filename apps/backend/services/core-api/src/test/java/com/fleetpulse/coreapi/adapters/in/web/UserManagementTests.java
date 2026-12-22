package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.fleetpulse.coreapi.support.AccessRecords;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class UserManagementTests {
    private static final String PATH = "/api/v1/users";
    private static final String SECRET = UUID.randomUUID().toString();
    private static final JsonMapper JSON = new JsonMapper();

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Container @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = FleetPulseContainers.redis();

    @Container
    static final GenericContainer<?> KEYCLOAK = keycloak();

    private static GenericContainer<?> keycloak() {
        try {
            String realm = Files.readString(Path.of(System.getProperty("fleetpulse.realm-file")))
                    .replace("${KEYCLOAK_BACKEND_SECRET}", SECRET)
                    .replace("${env.PUBLIC_HOSTNAME:localhost}", "localhost");
            return new GenericContainer<>("quay.io/keycloak/keycloak:26.0.8")
                    .withCopyToContainer(Transferable.of(realm), "/opt/keycloak/data/import/fleetpulse.json")
                    .withEnv("JAVA_OPTS_KC_HEAP", "-Xms64m -Xmx256m").withEnv("JAVA_OPTS_APPEND", "-XX:ActiveProcessorCount=2")
                    .withCommand("start-dev", "--import-realm").withExposedPorts(8080)
                    .waitingFor(Wait.forHttp("/realms/fleetpulse/.well-known/openid-configuration"))
                    .withStartupTimeout(Duration.ofMinutes(3));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("fleetpulse.keycloak.admin-url", () -> "http://" + KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080));
        registry.add("fleetpulse.keycloak.client-secret", () -> SECRET);
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    VehicleFixtures fixtures;

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
    }

    @Test
    void managesADriverAcrossKeycloakPostgresAndTheVehicleList() throws Exception {
        String email = "driver-" + UUID.randomUUID() + "@example.org";
        String input = """
                {"name":"Demo User","email":"%s","role":"DRIVER","phone":"+593991112222","vehicleIds":["%s"]}
                """.formatted(email, fixtures.vehicleA2);
        String created = mvc.perform(post(PATH).with(admin()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.temporaryPassword").isString())
                .andExpect(jsonPath("$.canStopEngine").value(false))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JSON.readTree(created).get("id").asString());
        String subject = jdbc.sql("SELECT keycloak_id FROM user_profile WHERE id = ?").param(id).query(String.class).single();
        mvc.perform(get("/api/v1/vehicles").with(as(subject, "DRIVER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(fixtures.vehicleA2.toString()));

        String url = PATH + "/" + id;
        mvc.perform(get(PATH).with(admin())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4));
        mvc.perform(get(url).with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.temporaryPassword").doesNotExist());
        String updatedEmail = "new-" + email;
        mvc.perform(put(url).with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(updatedEmail, "DRIVER", true, fixtures.vehicleA1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(updatedEmail))
                .andExpect(jsonPath("$.canStopEngine").value(true));
        mvc.perform(get("/api/v1/vehicles").with(as(subject, "DRIVER")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(fixtures.vehicleA1.toString()));
        mvc.perform(post(url + "/reset-password").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.temporaryPassword").isString());
        mvc.perform(delete(url).with(admin())).andExpect(status().isNoContent());
        mvc.perform(get(url).with(admin())).andExpect(status().isNotFound());
        assertThat(jdbc.sql("SELECT COUNT(*) FROM vehicle WHERE driver_id = ?").param(id).query(Integer.class).single()).isZero();

        // Creating the same email again must succeed after delete removes the identity.
        String ownerBody = body(updatedEmail, "VEHICLE_OWNER", false, fixtures.vehicleA1, fixtures.vehicleA2);
        mvc.perform(post(PATH).with(admin()).contentType(MediaType.APPLICATION_JSON).content(ownerBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.vehicleIds.length()").value(2));
        String owner = jdbc.sql("SELECT keycloak_id FROM user_profile WHERE email = ?")
                .param(updatedEmail).query(String.class).single();
        mvc.perform(get("/api/v1/vehicles").with(as(owner, "VEHICLE_OWNER")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].plate").value("A-001")).andExpect(jsonPath("$[1].plate").value("A-002"));
    }

    @Test
    void isolatesAccountsAndProtectsAdminsAndImmutableRoles() throws Exception {
        String url = PATH + "/" + fixtures.driverA;
        var other = as("admin-b", "ACCOUNT_ADMIN");
        String driver = body("driver@example.org", "DRIVER", false, fixtures.vehicleB1);
        var before = AccessRecords.read(jdbc);
        mvc.perform(get(url).with(other)).andExpect(status().isNotFound());
        mvc.perform(put(url).with(other).contentType(MediaType.APPLICATION_JSON).content(driver)).andExpect(status().isNotFound());
        mvc.perform(delete(url).with(other)).andExpect(status().isNotFound());
        mvc.perform(post(url + "/reset-password").with(other)).andExpect(status().isNotFound());
        assertThat(AccessRecords.read(jdbc)).isEqualTo(before);
        mvc.perform(delete(PATH + "/" + fixtures.adminA).with(admin())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MAIN_ADMIN_PROTECTED"));
        mvc.perform(put(url).with(admin()).contentType(MediaType.APPLICATION_JSON).content(driver))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNKNOWN_VEHICLE"));
        mvc.perform(put(url).with(admin()).contentType(MediaType.APPLICATION_JSON)
                        .content(body("owner@example.org", "VEHICLE_OWNER", false, fixtures.vehicleA1)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
        mvc.perform(get(PATH).with(as("driver-a", "DRIVER"))).andExpect(status().isForbidden());
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();
        mvc.perform(get(url).with(admin())).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PLAN_NOT_ALLOWED"));
    }

    @Test
    void preservesUserAndAssignmentsWhenAccountHistoryReferencesThem() throws Exception {
        jdbc.sql("""
                INSERT INTO engine_request (vehicle_id, reason, requested_by, status)
                VALUES (?, 'Test', ?, 'WAITING')
                """).param(fixtures.vehicleA1).param(fixtures.driverA).update();
        mvc.perform(delete(PATH + "/" + fixtures.driverA).with(admin())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USER_IN_USE"));
        mvc.perform(get(PATH + "/" + fixtures.driverA).with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleIds.length()").value(2));
    }

    private static RequestPostProcessor admin() {
        return as("admin-a", "ACCOUNT_ADMIN");
    }

    private static RequestPostProcessor as(String subject, String role) {
        return jwt().jwt(builder -> builder.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static String body(String email, String role, boolean permission, UUID... vehicles) {
        String ids = Arrays.stream(vehicles).map(id -> "\"" + id + "\"")
                .collect(Collectors.joining(","));
        String phone = "DRIVER".equals(role) ? "\"+593991112222\"" : "null";
        return """
                {"name":"Demo User","email":"%s","role":"%s","phone":%s,"canStopEngine":%s,"vehicleIds":[%s]}
                """.formatted(email, role, phone, permission, ids);
    }
}
