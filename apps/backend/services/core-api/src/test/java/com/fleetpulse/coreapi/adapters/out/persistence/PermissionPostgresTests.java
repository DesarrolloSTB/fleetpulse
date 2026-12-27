package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.Permissions;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the admin lets each user do, with the real schema (FTW-345). */
@Testcontainers(disabledWithoutDocker = true)
class PermissionPostgresTests {
    private static final byte[] DIGEST = new byte[32];

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcPhoneLinkAdapter phones;

    @BeforeEach
    void seed() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        phones = new JdbcPhoneLinkAdapter(jdbc);
    }

    @Test
    void anOwnerLinksTheirPhoneOnlyWhenTheyAlsoDrive() {
        assertThat(phones.link("owner-a", fixtures.vehicleA1, DIGEST)).isEmpty();
        assertThat(phones.link("driver-a", fixtures.vehicleA1, DIGEST)).isPresent();

        updateOwner(new Permissions(true, false, false, true));
        assertThat(phones.link("owner-a", fixtures.vehicleA1, DIGEST)).isPresent();
        assertThat(linkedBy()).isEqualTo("owner-a");
    }

    @Test
    void theirPhoneStopsWhenTheAdminTurnsItOff() {
        updateOwner(new Permissions(true, false, false, true));
        phones.link("owner-a", fixtures.vehicleA1, DIGEST);

        updateOwner(new Permissions(true, false, false, false));

        assertThat(linkedBy()).isNull();
    }

    @Test
    void theUpgradeKeepsWhatEachUserCanDoAndItsSecondRunChangesNothing() throws IOException {
        jdbc.sql("ALTER TABLE user_profile DROP COLUMN can_share_customer, DROP COLUMN also_drives").update();
        jdbc.sql("UPDATE user_profile SET can_share_links = (role <> 'DRIVER')").update();
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().getParent().resolve("upgrade-ftw-345.sql"));

        jdbc.sql(upgrade).update();
        assertThat(permissions("driver-a")).isEqualTo(new Permissions(false, false, false, false));
        assertThat(permissions("owner-a")).isEqualTo(new Permissions(true, true, false, true));

        updateOwner(new Permissions(true, false, false, false));
        jdbc.sql(upgrade).update();
        assertThat(permissions("owner-a")).isEqualTo(new Permissions(true, false, false, false));
    }

    private void updateOwner(Permissions permissions) {
        new JdbcUserDirectoryAdapter(jdbc).update(fixtures.accountA, fixtures.ownerA, new NewUser("owner-a",
                "owner-a@example.invalid", ManagedRole.VEHICLE_OWNER, null, false, permissions, List.of(fixtures.vehicleA1)));
    }

    private Permissions permissions(String subject) {
        return new JdbcUserProfileAdapter(jdbc).findBySubject(subject).orElseThrow().permissions();
    }

    private String linkedBy() {
        return phones.find("admin-a", fixtures.vehicleA1).orElseThrow().linkedBy();
    }
}
