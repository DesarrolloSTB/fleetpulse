package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FTW-192: PUT /v1/vehicles/{id} business rules. */
class UpdateVehicleUseCaseTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID OTHER_ACCOUNT = UUID.randomUUID();
    private static final UUID VEHICLE_1 = UUID.randomUUID();
    private static final UUID VEHICLE_2 = UUID.randomUUID();
    private static final UUID OTHER_VEHICLE = UUID.randomUUID();
    private static final UUID OWN_USER = UUID.randomUUID();

    private final List<AuditEvent> events = new ArrayList<>();
    private final FakeRegistry registry = new FakeRegistry();
    private int paidGps = 2;

    @BeforeEach
    void setUp() {
        registry.vehicles.put(VEHICLE_1, new Stored(ACCOUNT, "A-001", null, OWN_USER));
        registry.vehicles.put(VEHICLE_2, new Stored(ACCOUNT, "A-002", "350000000000002", null));
        registry.vehicles.put(OTHER_VEHICLE, new Stored(OTHER_ACCOUNT, "B-001", "350000000000003", null));
    }

    @Test
    void enteringImeiChangesStatusToInstalled() {
        VehicleSummary updated = useCase().update("admin", VEHICLE_1,
                new NewVehicle("A-001", VehicleType.CAR, "Corolla", OWN_USER, null, "350000000000001", "GT06"));

        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.action()).isEqualTo(AuditEvent.Action.VEHICLE_UPDATED);
            assertThat(event.targetId()).isEqualTo(updated.id());
            assertThat(event.accountId()).isEqualTo(ACCOUNT);
        });
        assertThat(updated.type()).isEqualTo(VehicleType.CAR);
        assertThat(updated.device().imei()).isEqualTo("350000000000001");
        assertThat(updated.device().installationStatus()).isEqualTo("INSTALLED");
    }

    @Test
    void changingAPhoneToGpsNeedsAPaidGpsSlotButEditingAGpsVehicleDoesNot() {
        paidGps = 1;
        registry.gpsVehicles.add(VEHICLE_2);

        assertRejected(VEHICLE_1, vehicle("A-001", "999"), Reason.PLAN_LIMIT_REACHED);
        assertThat(useCase().update("admin", VEHICLE_2, vehicle("A-009", "350000000000002")).plate())
                .isEqualTo("A-009");
    }

    @Test
    void watchRequiresGt06Device() {
        assertThatThrownBy(() -> useCase().update("admin", VEHICLE_1,
                        new NewVehicle("A-001", VehicleType.CAR, "Corolla", null, null, null, "PHONE", true, null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        r -> assertThat(r.reason()).isEqualTo(Reason.WATCH_NEEDS_GPS));
    }

    @Test
    void vehicleOfAnotherAccountIsRejectedAsNotFound() {
        assertRejected(OTHER_VEHICLE, vehicle("B-001", "999"), Reason.VEHICLE_NOT_FOUND);
    }

    @Test
    void duplicatePlateInSameAccountOrDuplicateImeiIsRejected() {
        assertRejected(VEHICLE_1, vehicle("A-002", "999"), Reason.PLATE_TAKEN);
        assertRejected(VEHICLE_1, vehicle("A-001", "350000000000003"), Reason.IMEI_TAKEN);
    }

    @Test
    void samePlateInAnotherAccountIsAllowed() {
        VehicleSummary updated = useCase().update("admin", VEHICLE_1, vehicle("B-001", "350000000000001"));

        assertThat(updated.plate()).isEqualTo("B-001");
    }

    @Test
    void rejectsAssigningDriverWhoAlreadyHasAnotherVehicleWhileKeepingSameDriverAllowed() {
        assertThat(useCase().update("admin", VEHICLE_1,
                new NewVehicle("A-001", VehicleType.TRUCK, "Hino", OWN_USER, null, "111", "GT06"))
                .driverId()).isEqualTo(OWN_USER);

        assertRejected(VEHICLE_2,
                new NewVehicle("A-002", VehicleType.TRUCK, "Hino", OWN_USER, null, "350000000000002", "GT06"),
                Reason.ONE_VEHICLE_PER_DRIVER);
    }

    private void assertRejected(UUID vehicleId, NewVehicle input, Reason reason) {
        assertThatThrownBy(() -> useCase().update("admin", vehicleId, input))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        r -> assertThat(r.reason()).isEqualTo(reason));
    }

    private UpdateVehicleUseCase useCase() {
        Account account = new Account(ACCOUNT, Plan.FLEET, AccountStatus.ACTIVE, 8, paidGps);
        return new UpdateVehicleUseCase(subject -> Optional.of(account), registry, events::add);
    }

    private static NewVehicle vehicle(String plate, String imei) {
        return new NewVehicle(plate, VehicleType.TRUCK, "Hino", null, null, imei, "GT06");
    }

    private record Stored(UUID accountId, String plate, String imei, UUID driverId) {
    }

    private static final class FakeRegistry implements VehicleRegistryPort {
        final Map<UUID, Stored> vehicles = new HashMap<>();
        final Set<UUID> gpsVehicles = new HashSet<>();

        @Override
        public <T> T withLockedAccount(UUID accountId, Supplier<T> work) {
            return work.get();
        }

        @Override
        public int countGpsByAccount(UUID accountId, UUID excludeVehicleId) {
            return (int) gpsVehicles.stream().filter(id -> !id.equals(excludeVehicleId)).count();
        }

        @Override
        public int countByAccount(UUID accountId) {
            return (int) vehicles.values().stream().filter(v -> v.accountId().equals(accountId)).count();
        }

        @Override
        public boolean plateExistsInAccount(UUID accountId, String plate) {
            return vehicles.values().stream()
                    .anyMatch(v -> v.accountId().equals(accountId) && v.plate().equals(plate));
        }

        @Override
        public boolean plateExistsInAccountExcluding(UUID accountId, String plate, UUID excludeVehicleId) {
            return vehicles.entrySet().stream()
                    .anyMatch(e -> !e.getKey().equals(excludeVehicleId)
                            && e.getValue().accountId().equals(accountId)
                            && e.getValue().plate().equals(plate));
        }

        @Override
        public boolean imeiExists(String imei) {
            return vehicles.values().stream().anyMatch(v -> imei.equals(v.imei()));
        }

        @Override
        public boolean imeiExistsExcluding(String imei, UUID excludeVehicleId) {
            return vehicles.entrySet().stream()
                    .anyMatch(e -> !e.getKey().equals(excludeVehicleId) && imei.equals(e.getValue().imei()));
        }

        @Override
        public boolean isUserOfAccount(UUID userId, UUID accountId) {
            return OWN_USER.equals(userId) && ACCOUNT.equals(accountId);
        }

        @Override
        public boolean driverHasAnotherVehicle(UUID driverId, UUID excludeVehicleId) {
            return vehicles.entrySet().stream()
                    .anyMatch(e -> !e.getKey().equals(excludeVehicleId) && driverId.equals(e.getValue().driverId()));
        }

        @Override
        public boolean existsInAccount(UUID vehicleId, UUID accountId) {
            Stored s = vehicles.get(vehicleId);
            return s != null && s.accountId().equals(accountId);
        }

        @Override
        public VehicleSummary save(UUID accountId, NewVehicle v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VehicleSummary update(UUID accountId, UUID vehicleId, NewVehicle v) {
            vehicles.put(vehicleId, new Stored(accountId, v.plate(), v.imei(), v.driverId()));
            return new VehicleSummary(vehicleId, v.plate(), v.type(), v.model(), v.driverId(), v.ownerId(),
                    new GpsDeviceInfo(v.imei(), v.deviceType(), v.installationStatus()));
        }
    }
}
