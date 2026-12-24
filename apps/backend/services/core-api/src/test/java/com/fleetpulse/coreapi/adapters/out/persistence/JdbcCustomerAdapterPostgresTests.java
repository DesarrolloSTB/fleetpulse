package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.usecase.ManageCustomersUseCase;
import com.fleetpulse.coreapi.application.usecase.TripAccess;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.application.usecase.TripRejected.Reason;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.trip.Customer;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JdbcCustomerAdapterPostgresTests {

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private static JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private ManageCustomersUseCase useCase;

    @BeforeAll
    static void connect() {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = JdbcClient.create(dataSource);
    }

    @BeforeEach
    void seed() {
        fixtures = VehicleFixtures.seed(jdbc);
        UserProfilePort profiles = subject -> {
            if ("admin-a".equals(subject)) {
                return Optional.of(profile(fixtures.adminA, fixtures.accountA, subject));
            }
            if ("admin-b".equals(subject)) {
                return Optional.of(profile(fixtures.adminB, fixtures.accountB, subject));
            }
            return Optional.empty();
        };
        useCase = new ManageCustomersUseCase(new TripAccess(profiles), new JdbcCustomerAdapter(jdbc));
    }

    @Test
    void accountIsolationHidesCustomersFromOtherAccounts() {
        Customer created = useCase.create("admin-a", "Ana", "ana@example.com", "+593991112222");

        assertThat(useCase.list("admin-a")).containsExactly(created);
        assertThat(useCase.list("admin-b")).isEmpty();
        assertThatThrownBy(() -> useCase.update("admin-b", created.id(), "Other", null, null))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_NOT_FOUND));
        assertThatThrownBy(() -> useCase.delete("admin-b", created.id()))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_NOT_FOUND));
    }

    @Test
    void duplicateNameInTheSameAccountIsRejected() {
        useCase.create("admin-a", "Ana", null, null);

        assertThatThrownBy(() -> useCase.create("admin-a", "Ana", null, null))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_NAME_TAKEN));
        assertThat(useCase.create("admin-b", "Ana", null, null).accountId()).isEqualTo(fixtures.accountB);
    }

    @Test
    void deletingCustomerWithTripsIsRejectedByTheDatabaseConstraint() {
        Customer created = useCase.create("admin-a", "Ana", null, null);
        jdbc.sql("""
                WITH t AS (INSERT INTO trip (vehicle_id, status) VALUES (:vehicleId, 'PLANNED') RETURNING id)
                INSERT INTO trip_route (trip_id, position, customer_id, origin, destination, planned_geometry, status)
                SELECT id, 1, :customerId, '{"lat":0,"lon":0}', '{"lat":1,"lon":1}',
                       '{"type":"LineString","coordinates":[[0,0],[1,1]]}', 'PLANNED' FROM t
                """)
                .param("vehicleId", fixtures.vehicleA1)
                .param("customerId", created.id())
                .update();

        assertThatThrownBy(() -> useCase.delete("admin-a", created.id()))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.CUSTOMER_HAS_TRIPS));
        assertThat(useCase.list("admin-a")).containsExactly(created);
    }

    private static UserProfile profile(java.util.UUID userId, java.util.UUID accountId, String subject) {
        return new UserProfile(userId, accountId, subject, "ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE, true);
    }
}
