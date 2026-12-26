package com.fleetpulse.assistant.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.assistant.application.port.out.FleetReadPort;
import com.fleetpulse.assistant.domain.mcp.AlertSnapshot;
import com.fleetpulse.assistant.domain.mcp.CallerContext;
import com.fleetpulse.assistant.domain.mcp.CallerRole;
import com.fleetpulse.assistant.domain.mcp.FleetToolException;
import com.fleetpulse.assistant.domain.mcp.FleetToolException.Reason;
import com.fleetpulse.assistant.domain.mcp.TripSnapshot;
import com.fleetpulse.assistant.domain.mcp.VehicleSnapshot;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FleetMcpToolsUseCaseTest {

    private static final Instant T0 = Instant.parse("2026-12-20T00:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-21T00:00:00Z");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID PROFILE_ID = UUID.randomUUID();

    @Test
    void businessActiveAndGraceCallersCanInvokeAllReadOnlyTools() {
        var vehicle = new VehicleSnapshot(UUID.randomUUID(), "PBA-101", "TRUCK", "Hino",
                "OFF", "LOCKED", false, 90, "GT06", "INSTALLED");
        var alert = new AlertSnapshot(UUID.randomUUID(), vehicle.id(), "PBA-101",
                "OVER_SPEED", "98", T0, null);
        var trip = new TripSnapshot(UUID.randomUUID(), vehicle.id(), "PBA-101",
                "ACTIVE", T0, T0, null, null, List.of());

        var port = new StubFleetPort(
                new CallerContext(ACCOUNT_ID, PROFILE_ID, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "ACTIVE"),
                List.of(vehicle), List.of(alert), List.of(trip));
        var useCase = new FleetMcpToolsUseCase(port);

        assertThat(useCase.listVehicles("sub-1", List.of("ACCOUNT_ADMIN"), null)).containsExactly(vehicle);
        assertThat(useCase.getVehicleStatus("sub-1", List.of("ACCOUNT_ADMIN"), "  PBA-101  ")).isEqualTo(vehicle);
        assertThat(useCase.listAlerts("sub-1", List.of("ACCOUNT_ADMIN"), T0, T1, "OVER_SPEED", 25))
                .containsExactly(alert);
        assertThat(useCase.listTrips("sub-1", List.of("ACCOUNT_ADMIN"), T0, T1, "ACTIVE", 100))
                .containsExactly(trip);

        var gracePort = new StubFleetPort(
                new CallerContext(ACCOUNT_ID, PROFILE_ID, CallerRole.DRIVER, "BUSINESS", "GRACE"),
                List.of(vehicle), List.of(alert), List.of(trip));
        var graceUseCase = new FleetMcpToolsUseCase(gracePort);
        assertThat(graceUseCase.listVehicles("sub-2", List.of("DRIVER"), 10)).containsExactly(vehicle);
    }

    @Test
    void rejectsNonBusinessPlansWithoutRunningFleetQueries() {
        for (String plan : List.of("PERSONAL", "FLEET")) {
            var port = new StubFleetPort(
                    new CallerContext(ACCOUNT_ID, PROFILE_ID, CallerRole.ACCOUNT_ADMIN, plan, "ACTIVE"),
                    List.of(), List.of(), List.of());
            var useCase = new FleetMcpToolsUseCase(port);

            assertThatThrownBy(() -> useCase.listVehicles("sub", List.of("ACCOUNT_ADMIN"), 10))
                    .isInstanceOf(FleetToolException.class)
                    .extracting(e -> ((FleetToolException) e).reason())
                    .isEqualTo(Reason.BUSINESS_PLAN_REQUIRED);
            assertThat(port.fleetQueries.get()).isZero();
        }
    }

    @Test
    void rejectsInactiveOrReadOnlyAccountsWithoutRunningFleetQueries() {
        for (String status : List.of("READ_ONLY", "PENDING_PAYMENT", "CANCELED")) {
            var port = new StubFleetPort(
                    new CallerContext(ACCOUNT_ID, PROFILE_ID, CallerRole.ACCOUNT_ADMIN, "BUSINESS", status),
                    List.of(), List.of(), List.of());
            var useCase = new FleetMcpToolsUseCase(port);

            assertThatThrownBy(() -> useCase.listAlerts("sub", List.of("ACCOUNT_ADMIN"), T0, T1, null, null))
                    .isInstanceOf(FleetToolException.class)
                    .extracting(e -> ((FleetToolException) e).reason())
                    .isEqualTo(Reason.ACCOUNT_NOT_ACTIVE);
            assertThat(port.fleetQueries.get()).isZero();
        }
    }

    @Test
    void rejectsWrongOrMismatchedRolesAndMissingAccounts() {
        var port = new StubFleetPort(
                new CallerContext(ACCOUNT_ID, PROFILE_ID, CallerRole.DRIVER, "BUSINESS", "ACTIVE"),
                List.of(), List.of(), List.of());
        var useCase = new FleetMcpToolsUseCase(port);

        for (List<String> roles : List.of(List.of("SCHEDULER"), List.<String>of(), List.of("UNKNOWN"))) {
            assertThatThrownBy(() -> useCase.listVehicles("sub", roles, 10))
                    .isInstanceOf(FleetToolException.class)
                    .extracting(e -> ((FleetToolException) e).reason())
                    .isEqualTo(Reason.UNAUTHORIZED_ROLE);
        }
        assertThat(port.callerLookups.get()).isZero();

        assertThatThrownBy(() -> useCase.listVehicles("sub", List.of("ACCOUNT_ADMIN"), 10))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.UNAUTHORIZED_ROLE);
        assertThat(port.fleetQueries.get()).isZero();

        var missingPort = new StubFleetPort(null, List.of(), List.of(), List.of());
        assertThatThrownBy(() -> new FleetMcpToolsUseCase(missingPort).listVehicles("missing", List.of("ACCOUNT_ADMIN"), 10))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.ACCOUNT_NOT_FOUND);
    }

    @Test
    void enforcesInputSizeAndRangeLimitsBeforeQueryingDatabase() {
        var port = new StubFleetPort(
                new CallerContext(ACCOUNT_ID, PROFILE_ID, CallerRole.ACCOUNT_ADMIN, "BUSINESS", "ACTIVE"),
                List.of(), List.of(), List.of());
        var useCase = new FleetMcpToolsUseCase(port);
        List<String> admin = List.of("ACCOUNT_ADMIN");

        assertInvalid(() -> useCase.getVehicleStatus("sub", admin, null));
        assertInvalid(() -> useCase.getVehicleStatus("sub", admin, "   "));
        assertInvalid(() -> useCase.getVehicleStatus("sub", admin, "P".repeat(21)));
        assertInvalid(() -> useCase.listVehicles("sub", admin, 0));
        assertInvalid(() -> useCase.listVehicles("sub", admin, 101));
        assertInvalid(() -> useCase.listAlerts("sub", admin, null, T1, null, null));
        assertInvalid(() -> useCase.listAlerts("sub", admin, T1, T0, null, null));
        assertInvalid(() -> useCase.listAlerts("sub", admin, T0, T0, null, null));
        assertInvalid(() -> useCase.listAlerts("sub", admin, T0, T0.plusSeconds(91L * 86400), null, null));
        assertInvalid(() -> useCase.listAlerts("sub", admin, T0, T1, "BAD_TYPE", null));
        assertInvalid(() -> useCase.listAlerts("sub", admin, T0, T1, "X".repeat(31), null));
        assertInvalid(() -> useCase.listTrips("sub", admin, T0, T1, "UNKNOWN", null));
        assertInvalid(() -> useCase.listTrips("sub", admin, T0, T1, "X".repeat(21), null));
        assertThat(port.callerLookups.get()).isZero();
        assertThat(port.fleetQueries.get()).isZero();

        assertThatThrownBy(() -> useCase.getVehicleStatus("sub", admin, "MISSING"))
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.VEHICLE_NOT_FOUND);
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(FleetToolException.class)
                .extracting(e -> ((FleetToolException) e).reason())
                .isEqualTo(Reason.INVALID_INPUT);
    }

    private static final class StubFleetPort implements FleetReadPort {
        private final CallerContext caller;
        private final List<VehicleSnapshot> vehicles;
        private final List<AlertSnapshot> alerts;
        private final List<TripSnapshot> trips;
        final AtomicInteger callerLookups = new AtomicInteger();
        final AtomicInteger fleetQueries = new AtomicInteger();

        StubFleetPort(
                CallerContext caller,
                List<VehicleSnapshot> vehicles,
                List<AlertSnapshot> alerts,
                List<TripSnapshot> trips) {
            this.caller = caller;
            this.vehicles = vehicles;
            this.alerts = alerts;
            this.trips = trips;
        }

        @Override
        public Optional<CallerContext> findCallerBySubject(String subject) {
            callerLookups.incrementAndGet();
            return Optional.ofNullable(caller);
        }

        @Override
        public List<VehicleSnapshot> listVehicles(CallerContext caller, int limit) {
            fleetQueries.incrementAndGet();
            return vehicles;
        }

        @Override
        public Optional<VehicleSnapshot> findVehicleByPlate(CallerContext caller, String plate) {
            fleetQueries.incrementAndGet();
            return vehicles.stream().filter(v -> v.plate().equalsIgnoreCase(plate)).findFirst();
        }

        @Override
        public List<AlertSnapshot> listAlerts(CallerContext caller, Instant from, Instant to, String type, int limit) {
            fleetQueries.incrementAndGet();
            return alerts;
        }

        @Override
        public List<TripSnapshot> listTrips(CallerContext caller, Instant from, Instant to, String status, int limit) {
            fleetQueries.incrementAndGet();
            return trips;
        }
    }
}
