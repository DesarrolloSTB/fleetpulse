package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.DeviceReport;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDevices;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests of the use case (FTW-55): plain Java, no Spring and no database. The two ports are
 * replaced by lambdas, and the clock is fixed so the result never depends on the real time.
 */
class ListVisibleVehiclesUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final LiveStatePort NO_LIVE_STATE = (id, now) -> Optional.empty();

    @Test
    void attachesLiveStateWhenPresentAndLeavesNullWhenAbsent() {
        VehicleSummary withGps = vehicle("A-001");
        VehicleSummary withoutGps = vehicle("A-002");
        LiveState live = new LiveState(-0.22, -78.49, 42.0, 180.0, true, NOW, true, VehicleStatus.ONLINE, null, NOW,
                null, null, null, null, null);

        List<VehicleWithLiveState> result = useCase(
                subject -> List.of(withGps, withoutGps),
                (id, now) -> id.equals(withGps.id()) ? Optional.of(live) : Optional.empty())
                .execute("admin-a");

        assertThat(result).containsExactly(
                new VehicleWithLiveState(withGps, live),
                new VehicleWithLiveState(withoutGps, null));
    }

    @Test
    void addsTheDevicesOnlyWhenTheVehicleHasAGps() {
        VehicleSummary phone = vehicle("A-001");
        VehicleSummary gps = new VehicleSummary(UUID.randomUUID(), "A-002", VehicleType.TRUCK, "Actros", null, List.of(),
                new GpsDeviceInfo("222", "GT06", "INSTALLED"));
        var devices = new VehicleDevices(new DeviceReport(NOW, true), null, false, false);
        LiveStatePort reports = new LiveStatePort() {
            @Override
            public Optional<LiveState> findLiveState(UUID id, Instant now) {
                return Optional.empty();
            }

            @Override
            public Optional<VehicleDevices> findDevices(UUID id, Instant now) {
                return Optional.of(devices);
            }
        };

        assertThat(useCase(subject -> List.of(gps, phone), reports).execute("admin-a")).containsExactly(
                new VehicleWithLiveState(gps, null, devices), new VehicleWithLiveState(phone, null, null));
    }

    @Test
    void asksTheCatalogWithTheSubjectOfTheToken() {
        List<String> subjects = new ArrayList<>();

        useCase(subject -> {
            subjects.add(subject);
            return List.of();
        }, NO_LIVE_STATE).execute("driver-a");

        assertThat(subjects).containsExactly("driver-a");
    }

    @Test
    void usesTheSameInstantOfTheClockForEveryVehicle() {
        List<Instant> instants = new ArrayList<>();

        useCase(subject -> List.of(vehicle("A-001"), vehicle("A-002")), (id, now) -> {
            instants.add(now);
            return Optional.empty();
        }).execute("admin-a");

        assertThat(instants).containsExactly(NOW, NOW);
    }

    @Test
    void keepsTheOrderOfTheCatalog() {
        List<VehicleSummary> vehicles = List.of(vehicle("C-003"), vehicle("A-001"), vehicle("B-002"));

        assertThat(useCase(subject -> vehicles, NO_LIVE_STATE).execute("admin-a"))
                .extracting(item -> item.vehicle().plate())
                .containsExactly("C-003", "A-001", "B-002");
    }

    @Test
    void returnsAnEmptyListWithoutAskingForLiveState() {
        List<UUID> asked = new ArrayList<>();

        List<VehicleWithLiveState> result = useCase(subject -> List.of(), (id, now) -> {
            asked.add(id);
            return Optional.empty();
        }).execute("unknown");

        assertThat(result).isEmpty();
        assertThat(asked).isEmpty();
    }

    private static ListVisibleVehiclesUseCase useCase(VehicleCatalogPort catalog, LiveStatePort liveState) {
        return new ListVisibleVehiclesUseCase(catalog, liveState, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static VehicleSummary vehicle(String plate) {
        return new VehicleSummary(UUID.randomUUID(), plate, VehicleType.PICKUP, "Hilux", null, List.of(),
                new GpsDeviceInfo("111", "PHONE", "INSTALLED"));
    }
}
