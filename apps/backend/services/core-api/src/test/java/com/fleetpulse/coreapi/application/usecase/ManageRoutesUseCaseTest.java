package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.RouteCalculatorPort;
import com.fleetpulse.coreapi.application.port.out.SavedRoutePort;
import com.fleetpulse.coreapi.application.usecase.TripRejected.Reason;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import com.fleetpulse.coreapi.domain.trip.RouteUse;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageRoutesUseCaseTest {
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final Place ORIGIN = new Place("Origin", 0.0, 0.0);
    private static final Place DESTINATION = new Place("Destination", 0.0, 1.0);
    private static final LineString LINE = new LineString(List.of(
            List.of(0.0, 0.0), List.of(1.0, 0.0)));

    private final FakeRoutes routes = new FakeRoutes();
    private final FakeCalculator calculator = new FakeCalculator();

    @Test
    void createAndUpdateSaveTheCalculationTypeActuallyUsed() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE));

        SavedRoute created = useCase.create("admin", "North", ORIGIN, DESTINATION, CalculationType.TRUCK, true);
        assertThat(created.calculationType()).isEqualTo(CalculationType.CAR);
        assertThat(created.geometry()).isEqualTo(LINE);
        assertThat(calculator.requests).containsExactly(CalculationType.TRUCK);

        SavedRoute updated = useCase.update("admin", created.id(), "South",
                DESTINATION, ORIGIN, CalculationType.STRAIGHT_LINE);
        assertThat(updated.name()).isEqualTo("South");
        assertThat(updated.calculationType()).isEqualTo(CalculationType.STRAIGHT_LINE);
        assertThat(useCase.list("admin", true)).containsExactly(new RouteUse(updated, 0, null));
    }

    @Test
    void invalidCoordinatesAndTypeAreRejectedBeforeCalculating() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> useCase.calculate("admin", new Place("Bad", 91.0, 0.0), DESTINATION,
                CalculationType.CAR))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.INVALID_PLACE));
        assertThatThrownBy(() -> useCase.calculate("admin", ORIGIN, new Place("Bad", 0.0, 181.0),
                CalculationType.CAR))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.INVALID_PLACE));
        assertThatThrownBy(() -> useCase.calculate("admin", ORIGIN, DESTINATION, null))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.INVALID_ROUTE));
        assertThat(calculator.requests).isEmpty();
    }

    @Test
    void missingOrOtherAccountRouteIsNotFound() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE));
        SavedRoute other = new SavedRoute(UUID.randomUUID(), UUID.randomUUID(), "Other",
                ORIGIN, DESTINATION, LINE, CalculationType.CAR);
        routes.rows.add(other);

        assertThat(useCase.list("admin", true)).isEmpty();
        assertThatThrownBy(() -> useCase.keep("admin", other.id(), "Name")).hasMessage("ROUTE_NOT_FOUND");
        assertThatThrownBy(() -> useCase.update("admin", other.id(), "Name", ORIGIN, DESTINATION,
                CalculationType.CAR))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.ROUTE_NOT_FOUND));
        assertThatThrownBy(() -> useCase.delete("admin", other.id()))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.ROUTE_NOT_FOUND));
        assertThat(calculator.requests).isEmpty();
    }

    @Test
    void aRouteOfAPendingTripIsNotDeleted() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", Plan.FLEET, AccountStatus.ACTIVE));
        UUID id = useCase.create("admin", "North", ORIGIN, DESTINATION, CalculationType.CAR, true).id();
        routes.pending.add(id);
        assertThatThrownBy(() -> useCase.delete("admin", id)).hasMessage("ROUTE_IN_USE");
        routes.pending.clear();
        useCase.delete("admin", id);
        assertThat(routes.rows).isEmpty();
    }

    @Test
    void planAndRoleAreCheckedBySharedAccess() {
        var personal = useCase(profile("ACCOUNT_ADMIN", Plan.PERSONAL, AccountStatus.ACTIVE));
        assertThatThrownBy(() -> personal.calculate("admin", ORIGIN, DESTINATION, CalculationType.CAR))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.PLAN_NOT_ALLOWED));

        var driver = useCase(profile("DRIVER", Plan.FLEET, AccountStatus.ACTIVE));
        assertThatThrownBy(() -> driver.create("driver", "North", ORIGIN, DESTINATION, CalculationType.CAR, true))
                .isInstanceOfSatisfying(TripRejected.class,
                        error -> assertThat(error.reason()).isEqualTo(Reason.ROLE_NOT_ALLOWED));
        assertThatThrownBy(() -> driver.list("driver", false)).hasMessage("ROLE_NOT_ALLOWED");
        assertThatThrownBy(() -> driver.keep("driver", UUID.randomUUID(), "North")).hasMessage("ROLE_NOT_ALLOWED");
    }

    private ManageRoutesUseCase useCase(UserProfile profile) {
        return new ManageRoutesUseCase(new TripAccess(subject -> Optional.of(profile)), routes, calculator);
    }

    private static UserProfile profile(String role, Plan plan, AccountStatus status) {
        return new UserProfile(UUID.randomUUID(), ACCOUNT_ID, "Admin", role, plan, status, true);
    }

    private static final class FakeCalculator implements RouteCalculatorPort {
        final List<CalculationType> requests = new ArrayList<>();

        @Override
        public RouteCalculation calculate(Place origin, Place destination, CalculationType requested) {
            requests.add(requested);
            CalculationType actual = requested == CalculationType.TRUCK ? CalculationType.CAR : requested;
            return new RouteCalculation(LINE, 111.2, 166.8, actual);
        }
    }

    private static final class FakeRoutes implements SavedRoutePort {
        final List<SavedRoute> rows = new ArrayList<>();
        final List<UUID> pending = new ArrayList<>();

        @Override
        public List<RouteUse> findByAccount(UUID accountId, boolean listed) {
            return rows.stream().filter(row -> row.accountId().equals(accountId)).map(row -> new RouteUse(row, 0, null)).toList();
        }

        @Override
        public boolean keep(UUID accountId, UUID routeId, String name) {
            return findById(accountId, routeId).isPresent();
        }

        @Override
        public Optional<SavedRoute> findById(UUID accountId, UUID routeId) {
            return rows.stream().filter(row -> row.accountId().equals(accountId) && row.id().equals(routeId))
                    .findFirst();
        }

        @Override
        public SavedRoute create(UUID accountId, String name, Place origin, Place destination,
                                 LineString geometry, CalculationType calculationType, boolean listed) {
            SavedRoute route = new SavedRoute(UUID.randomUUID(), accountId, name, origin, destination,
                    geometry, calculationType);
            rows.add(route);
            return route;
        }

        @Override
        public Optional<SavedRoute> update(UUID accountId, UUID routeId, String name, Place origin,
                                           Place destination, LineString geometry, CalculationType calculationType) {
            for (int i = 0; i < rows.size(); i++) {
                SavedRoute row = rows.get(i);
                if (row.accountId().equals(accountId) && row.id().equals(routeId)) {
                    SavedRoute updated = new SavedRoute(routeId, accountId, name, origin, destination,
                            geometry, calculationType);
                    rows.set(i, updated);
                    return Optional.of(updated);
                }
            }
            return Optional.empty();
        }

        @Override
        public boolean isPending(UUID accountId, UUID routeId) {
            return pending.contains(routeId);
        }

        @Override
        public boolean delete(UUID accountId, UUID routeId) {
            return rows.removeIf(row -> row.accountId().equals(accountId) && row.id().equals(routeId));
        }
    }
}
