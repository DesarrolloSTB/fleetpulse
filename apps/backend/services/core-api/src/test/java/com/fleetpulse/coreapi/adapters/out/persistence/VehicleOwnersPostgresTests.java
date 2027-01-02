package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** A vehicle with several owners (FTW-369). A-001 starts with owner-a. */
@Testcontainers(disabledWithoutDocker = true)
class VehicleOwnersPostgresTests {
    private static final Instant FUTURE = Instant.now().plusSeconds(3600);

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcShareLinkAdapter links;
    private JdbcUserDirectoryAdapter users;
    private JdbcVehicleRegistryAdapter registry;
    private UUID second;

    @BeforeEach
    void addASecondOwner() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        links = new JdbcShareLinkAdapter(jdbc);
        users = new JdbcUserDirectoryAdapter(jdbc, links);
        registry = new JdbcVehicleRegistryAdapter(jdbc, links);
        second = users.save(fixtures.accountA, "owner-2", owner("owner-2", fixtures.vehicleA1)).id();
    }

    @Test
    void aNewOwnerDoesNotTakeTheVehicleFromTheFirstOne() {
        assertThat(owners()).containsExactlyInAnyOrder(fixtures.ownerA, second);
        var catalog = new JdbcVehicleCatalogAdapter(jdbc);
        assertThat(catalog.findVisibleTo("owner-a")).extracting(VehicleSummary::plate).containsExactly("A-001");
        assertThat(catalog.findVisibleTo("owner-2")).singleElement()
                .satisfies(vehicle -> assertThat(vehicle.ownerIds()).containsExactlyInAnyOrder(fixtures.ownerA, second));
        var access = new JdbcChannelAccessAdapter(jdbc);
        assertThat(access.isVehicleOwner("owner-a", fixtures.vehicleA1)).isTrue();
        assertThat(access.isVehicleOwner("owner-2", fixtures.vehicleA1)).isTrue();
        assertThat(access.isVehicleOwner("owner-2", fixtures.vehicleA3)).isFalse();
    }

    @Test
    void theAlertsAndTheSosReachEveryOwner() {
        assertThat(jdbc.sql("SELECT " + AlertRecipients.SQL + " FROM vehicle v WHERE v.id = ?")
                .param(fixtures.vehicleA1).query(String.class).single())
                .contains("admin-a@", "owner-a@", "owner-2@").doesNotContain("driver-a@");
        var sos = new JdbcSosAdapter(jdbc);
        assertThat(sos.findVehicleContext("owner-a", fixtures.vehicleA1).orElseThrow().owns()).isTrue();
        assertThat(sos.findVehicleContext("owner-2", fixtures.vehicleA1).orElseThrow().owns()).isTrue();
        assertThat(sos.findVehicleContext("owner-2", fixtures.vehicleA3).orElseThrow().owns()).isFalse();
    }

    @Test
    void removingOneOwnerInTheVehicleFormEndsOnlyTheirLinks() {
        links.save(fixtures.vehicleA1, "first", FUTURE, fixtures.ownerA, null);
        links.save(fixtures.vehicleA1, "second", FUTURE, second, null);

        registry.update(fixtures.accountA, fixtures.vehicleA1, vehicle(List.of(second)));

        assertThat(owners()).containsExactly(second);
        assertThat(links.findByToken("first").orElseThrow().revoked()).isTrue();
        assertThat(links.findByToken("second").orElseThrow().revoked()).isFalse();
    }

    @Test
    void thePhoneOfAnOwnerIsAGpsOnlyWhileTheyHaveTheVehicle() {
        jdbc.sql("UPDATE user_profile SET also_drives = TRUE WHERE id = ?").param(second).update();
        new JdbcPhoneLinkAdapter(jdbc).link("owner-2", fixtures.vehicleA1, new byte[32]).orElseThrow();

        registry.update(fixtures.accountA, fixtures.vehicleA1, vehicle(List.of(second)));
        assertThat(phoneWorks()).isTrue();

        registry.update(fixtures.accountA, fixtures.vehicleA1, vehicle(List.of(fixtures.ownerA)));
        assertThat(phoneWorks()).isFalse();
    }

    @Test
    void theUserFormAndADeletedUserLeaveTheOtherOwner() {
        users.update(fixtures.accountA, fixtures.ownerA, owner("owner-a", fixtures.vehicleA3));
        assertThat(owners()).containsExactly(second);

        users.update(fixtures.accountA, fixtures.ownerA, owner("owner-a", fixtures.vehicleA1, fixtures.vehicleA3));
        users.delete(fixtures.accountA, second);
        assertThat(owners()).containsExactly(fixtures.ownerA);
    }

    @Test
    void theUpgradeOfAnOldDatabaseKeepsTheOwnerAndCanRunTwice() throws IOException {
        jdbc.sql("DROP TABLE vehicle_owner").update();
        jdbc.sql("ALTER TABLE vehicle ADD COLUMN owner_id UUID REFERENCES user_profile (id)").update();
        jdbc.sql("CREATE OR REPLACE TRIGGER revoke_reassigned_phone AFTER UPDATE OF driver_id, owner_id ON vehicle"
                + " FOR EACH ROW EXECUTE FUNCTION revoke_reassigned_phone()").update();
        jdbc.sql("UPDATE vehicle SET owner_id = ? WHERE id = ?").params(fixtures.ownerA, fixtures.vehicleA1).update();
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-369.sql"))
                + Files.readString(FleetPulseContainers.schemaSql());

        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update();

        assertThat(owners()).containsExactly(fixtures.ownerA);
    }

    private static NewUser owner(String name, UUID... vehicles) {
        return new NewUser(name, name + "@example.invalid", ManagedRole.VEHICLE_OWNER, null, false, true, List.of(vehicles));
    }

    private static NewVehicle vehicle(List<UUID> owners) {
        return new NewVehicle("A-001", VehicleType.PICKUP, "Hilux", null, owners, null, "PHONE");
    }

    private List<UUID> owners() {
        return jdbc.sql("SELECT user_id FROM vehicle_owner WHERE vehicle_id = ?").param(fixtures.vehicleA1).query(UUID.class).list();
    }

    private boolean phoneWorks() {
        return jdbc.sql("SELECT token_digest IS NOT NULL FROM phone_tracker_link").query(Boolean.class).single();
    }
}
