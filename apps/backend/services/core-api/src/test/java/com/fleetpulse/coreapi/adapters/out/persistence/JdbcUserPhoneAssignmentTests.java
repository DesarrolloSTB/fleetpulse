package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.Permissions;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JdbcUserPhoneAssignmentTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @ParameterizedTest
    @EnumSource(value = ManagedRole.class, names = {"DRIVER", "VEHICLE_OWNER"})
    void onlyRemovingTheLinkedVehicleRevokesItsCredential(ManagedRole role) {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var fixtures = VehicleFixtures.seed(jdbc);
        var adapter = new JdbcUserDirectoryAdapter(jdbc);
        UUID user = role == ManagedRole.DRIVER ? fixtures.driverA : fixtures.ownerA;
        jdbc.sql("""
                INSERT INTO phone_tracker_link (device_id, linked_by, token_digest)
                SELECT id, ?, digest('test credential', 'sha256') FROM gps_device WHERE vehicle_id = ?
                """).params(user, fixtures.vehicleA1).update();
        var active = jdbc.sql("SELECT token_digest IS NOT NULL FROM phone_tracker_link WHERE linked_by = ?")
                .param(user).query(Boolean.class);

        // An owner keeps the phone only while they also drive (FTW-345).
        var aboard = new Permissions(true, true, false, true);
        var keepPhone = new NewUser("Edited name", "edited@example.test", role, null, false, aboard, List.of(fixtures.vehicleA1));
        adapter.update(fixtures.accountA, user, keepPhone);
        assertThat(active.single()).isTrue();
        assertThat(adapter.find(fixtures.accountA, user).orElseThrow().user().vehicleIds())
                .containsExactly(fixtures.vehicleA1);

        var move = new NewUser("Edited name", "edited@example.test", role, null, false, aboard, List.of(fixtures.vehicleA2));
        adapter.update(fixtures.accountA, user, move);
        assertThat(active.single()).isFalse();
        adapter.update(fixtures.accountA, user, keepPhone);
        assertThat(active.single()).isFalse();
    }
}
