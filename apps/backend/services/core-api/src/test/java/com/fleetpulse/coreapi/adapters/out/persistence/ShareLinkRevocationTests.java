package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:share-link-revocation-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ShareLinkRevocationTests {

    private static final UUID ACCOUNT_A = UUID.randomUUID();
    private static final UUID ACCOUNT_B = UUID.randomUUID();
    private static final UUID ADMIN_A = UUID.randomUUID();
    private static final UUID DRIVER_A = UUID.randomUUID();
    private static final UUID OWNER_A = UUID.randomUUID();
    private static final UUID DRIVER_B = UUID.randomUUID();
    private static final UUID VEHICLE_A = UUID.randomUUID();
    private static final UUID VEHICLE_B = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private JdbcShareLinkAdapter shareLinks;
    @Autowired
    private JdbcUserDirectoryAdapter userDirectory;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private LiveStatePort liveState;

    private Instant future;

    @BeforeAll
    void createSchema() {
        jdbc.sql("CREATE TABLE account (id UUID, plan VARCHAR, status VARCHAR, phone_vehicles INT, gps_vehicles INT)")
                .update();
        jdbc.sql("""
                CREATE TABLE user_profile (id UUID PRIMARY KEY, account_id UUID, keycloak_id VARCHAR UNIQUE,
                                           role VARCHAR, name VARCHAR, email VARCHAR UNIQUE, phone VARCHAR,
                                           is_main_admin BOOLEAN, can_stop_engine BOOLEAN, can_share_links BOOLEAN,
                                           can_add_trips BOOLEAN, can_share_customer BOOLEAN DEFAULT FALSE,
                                           also_drives BOOLEAN DEFAULT FALSE)
                """).update();
        jdbc.sql("""
                CREATE TABLE vehicle (id UUID PRIMARY KEY, account_id UUID, driver_id UUID REFERENCES user_profile(id) ON DELETE SET NULL,
                                      plate VARCHAR, type VARCHAR, model VARCHAR,
                                      engine_state VARCHAR, doors_state VARCHAR,
                                      watch BOOLEAN, watch_armed BOOLEAN, watch_since TIMESTAMP WITH TIME ZONE, speed_limit SMALLINT,
                                      state VARCHAR DEFAULT 'ACTIVE', archived_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                CREATE TABLE vehicle_owner (vehicle_id UUID REFERENCES vehicle(id) ON DELETE CASCADE,
                                            user_id UUID REFERENCES user_profile(id) ON DELETE CASCADE,
                                            PRIMARY KEY (vehicle_id, user_id))
                """).update();
        jdbc.sql("CREATE TABLE gps_device (vehicle_id UUID, imei VARCHAR, type VARCHAR, installation_status VARCHAR)")
                .update();
        jdbc.sql("CREATE TABLE trip (id UUID, vehicle_id UUID, status VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE trip_route (id UUID, trip_id UUID, customer_id UUID, position INT, status VARCHAR,
                                         planned_geometry VARCHAR, destination VARCHAR, started_at TIMESTAMP WITH TIME ZONE,
                                         arrived_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                CREATE TABLE share_link (id UUID PRIMARY KEY, token VARCHAR, kind VARCHAR, trip_id UUID, vehicle_id UUID,
                                         created_by UUID REFERENCES user_profile(id) ON DELETE SET NULL,
                                         expires_at TIMESTAMP WITH TIME ZONE, revoked BOOLEAN, customer_id UUID,
                                         created_at TIMESTAMP WITH TIME ZONE, until_route_id UUID)
                """).update();
    }

    @BeforeEach
    void seedData() {
        org.mockito.Mockito.when(liveState.findLiveState(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(Optional.empty());
        future = Instant.now().plus(2, ChronoUnit.HOURS);

        jdbc.sql("DELETE FROM share_link").update();
        jdbc.sql("DELETE FROM gps_device").update();
        jdbc.sql("DELETE FROM vehicle").update();
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();

        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 25, 0)").param(ACCOUNT_A).update();
        jdbc.sql("INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', 25, 0)").param(ACCOUNT_B).update();

        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'admin-a', 'ACCOUNT_ADMIN', 'Admin A', 'admin-a@test.io', NULL, TRUE, FALSE, TRUE, FALSE, FALSE, FALSE)")
                .params(ADMIN_A, ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'driver-a', 'DRIVER', 'Driver A', 'driver-a@test.io', '+593990001111', FALSE, FALSE, TRUE, FALSE, FALSE, FALSE)")
                .params(DRIVER_A, ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'owner-a', 'VEHICLE_OWNER', 'Owner A', 'owner-a@test.io', NULL, FALSE, FALSE, TRUE, FALSE, FALSE, FALSE)")
                .params(OWNER_A, ACCOUNT_A).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, ?, 'driver-b', 'DRIVER', 'Driver B', 'driver-b@test.io', '+593990002222', FALSE, FALSE, TRUE, FALSE, FALSE, FALSE)")
                .params(DRIVER_B, ACCOUNT_B).update();

        jdbc.sql("INSERT INTO vehicle (id, account_id, driver_id, plate, type, model, engine_state, doors_state, watch, watch_armed, speed_limit) VALUES (?, ?, ?, 'A-001', 'TRUCK', 'Hino', 'OFF', 'LOCKED', FALSE, FALSE, NULL)")
                .params(VEHICLE_A, ACCOUNT_A, DRIVER_A).update();
        jdbc.sql("INSERT INTO vehicle_owner VALUES (?, ?)").params(VEHICLE_A, OWNER_A).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, '111111111111111', 'GT06', 'INSTALLED')")
                .param(VEHICLE_A).update();

        jdbc.sql("INSERT INTO vehicle (id, account_id, driver_id, plate, type, model, engine_state, doors_state, watch, watch_armed, speed_limit) VALUES (?, ?, ?, 'B-001', 'TRUCK', 'Hino', 'OFF', 'LOCKED', FALSE, FALSE, NULL)")
                .params(VEHICLE_B, ACCOUNT_B, DRIVER_B).update();
        jdbc.sql("INSERT INTO gps_device VALUES (?, '222222222222222', 'GT06', 'INSTALLED')")
                .param(VEHICLE_B).update();
    }

    @Test
    void reassignDriverFromUserFormRevokesDriverLinkButKeepsAdminLegacyAndOtherAccount() throws Exception {
        shareLinks.save(VEHICLE_A, "drv-tok", future, DRIVER_A, null);
        shareLinks.save(VEHICLE_A, "adm-tok", future, ADMIN_A, null);
        shareLinks.save(VEHICLE_A, "legacy-tok", future, null, null);
        shareLinks.save(VEHICLE_B, "other-acc-tok", future, DRIVER_B, null);

        userDirectory.update(ACCOUNT_A, DRIVER_A, new NewUser(
                "Driver A", "driver-a@test.io", ManagedRole.DRIVER, "+593990001111", false, true, List.of()));

        assertRevoked("drv-tok");
        assertActive("adm-tok");
        assertActive("legacy-tok");
        assertActive("other-acc-tok");
    }

    @Test
    void turningOffCanShareLinksRevokesDriverLink() throws Exception {
        shareLinks.save(VEHICLE_A, "drv-tok", future, DRIVER_A, null);

        userDirectory.update(ACCOUNT_A, DRIVER_A, new NewUser(
                "Driver A", "driver-a@test.io", ManagedRole.DRIVER, "+593990001111",
                false, false, List.of(VEHICLE_A)));

        assertRevoked("drv-tok");
    }

    @Test
    void deletingUserRevokesTheirLinksBeforeSettingCreatedByNull() throws Exception {
        shareLinks.save(VEHICLE_A, "drv-tok", future, DRIVER_A, null);
        shareLinks.save(VEHICLE_A, "adm-tok", future, ADMIN_A, null);

        userDirectory.delete(ACCOUNT_A, DRIVER_A);

        assertRevoked("drv-tok");
        assertActive("adm-tok");
    }

    @Test
    void editingOnlyNameOrPhoneKeepsDriverLinksActive() throws Exception {
        shareLinks.save(VEHICLE_A, "drv-tok", future, DRIVER_A, null);

        userDirectory.update(ACCOUNT_A, DRIVER_A, new NewUser(
                "Driver A Renamed", "driver-a@test.io", ManagedRole.DRIVER, "+593999999999",
                false, true, List.of(VEHICLE_A)));

        assertActive("drv-tok");
    }

    @Test
    void conditionalSaveRejectsIneligibleCreator() {
        userDirectory.update(ACCOUNT_A, DRIVER_A, new NewUser(
                "Driver A", "driver-a@test.io", ManagedRole.DRIVER, "+593990001111",
                false, false, List.of(VEHICLE_A)));

        assertThatThrownBy(() -> shareLinks.save(VEHICLE_A, "race-tok", future, DRIVER_A, null))
                .isInstanceOf(ShareLinkRejected.class);
        assertThat(shareLinks.findByToken("race-tok")).isEmpty();
    }

    private void assertRevoked(String token) throws Exception {
        mvc.perform(get("/api/public/track/{token}", token))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("LINK_REVOKED"));
    }

    private void assertActive(String token) throws Exception {
        mvc.perform(get("/api/public/track/{token}", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plate").isNotEmpty());
    }
}
