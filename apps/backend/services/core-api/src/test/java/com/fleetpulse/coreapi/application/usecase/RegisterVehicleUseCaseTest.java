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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** FTW-116, FTW-192: rules of US-03 #1 to #4 with an in-memory registry. */
class RegisterVehicleUseCaseTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID OTHER_ACCOUNT = UUID.randomUUID();
    private static final UUID OWN_USER = UUID.randomUUID();

    private final List<AuditEvent> events = new ArrayList<>();
    private final FakeRegistry registry = new FakeRegistry();

    @Test
    void savesAGt06VehicleWithImeiAsInstalled() {
        VehicleSummary saved = useCase(Plan.FLEET).register("admin", vehicle("PBA-1", "111", "GT06", OWN_USER));

        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.action()).isEqualTo(AuditEvent.Action.VEHICLE_CREATED);
            assertThat(event.targetId()).isEqualTo(saved.id());
            assertThat(event.accountId()).isEqualTo(ACCOUNT);
        });
        assertThat(saved.plate()).isEqualTo("PBA-1");
        assertThat(saved.type()).isEqualTo(VehicleType.TRUCK);
        assertThat(saved.device().installationStatus()).isEqualTo("INSTALLED");
        assertThat(registry.saved).containsExactly(saved);
    }

    @Test
    void savesAVehicleWithoutImeiAsPending() {
        VehicleSummary saved = useCase(Plan.FLEET).register("admin", vehicle("PBA-2", null, "GT06", null));

        assertThat(saved.device().imei()).isNull();
        assertThat(saved.device().installationStatus()).isEqualTo("PENDING");
    }

    @Test
    void allPlansAcceptPhoneDevices() {
        assertThat(useCase(Plan.PERSONAL).register("admin", vehicle("PBA-1", null, "PHONE", null))
                .device().type()).isEqualTo("PHONE");
        assertThat(useCase(Plan.FLEET).register("admin", vehicle("PBA-2", null, "PHONE", null))
                .device().type()).isEqualTo("PHONE");
        assertThat(useCase(Plan.BUSINESS).register("admin", vehicle("PBA-3", null, "PHONE", null))
                .device().type()).isEqualTo("PHONE");
    }

    @Test
    void personalAccountCannotAddAFourthVehicle() {
        registry.count = 3;

        assertThatThrownBy(() -> useCase(Plan.PERSONAL).register("admin", vehicle("PBA-1", "111", "PHONE", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxVehicles", 3);
                });
        assertThat(registry.saved).isEmpty();
    }

    @Test
    void fleetAccountCannotAddA26thVehicle() {
        registry.count = 25;

        assertThatThrownBy(() -> useCase(Plan.FLEET).register("admin", vehicle("PBA-1", "111", "GT06", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxVehicles", 25);
                });
        assertThat(registry.saved).isEmpty();
    }

    @Test
    void businessAccountCannotAddA101stVehicle() {
        registry.count = 100;

        assertThatThrownBy(() -> useCase(Plan.BUSINESS).register("admin", vehicle("PBA-1", "111", "GT06", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxVehicles", 100);
                });
        assertThat(registry.saved).isEmpty();
    }

    @Test
    void paidVehicleLimitRejectsTheEleventhVehicleUntilPaidCountIncreases() {
        registry.count = 10;

        assertThatThrownBy(() -> useCase(Plan.FLEET, 6, 4)
                .register("admin", vehicle("PBA-11", "111", "GT06", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxVehicles", 10);
                });
        assertThat(registry.saved).isEmpty();

        assertThat(useCase(Plan.FLEET, 7, 4)
                .register("admin", vehicle("PBA-11", "111", "GT06", null)).plate())
                .isEqualTo("PBA-11");
    }

    @Test
    void aGpsVehicleNeedsAPaidGpsSlotAndAPhoneMayUseAnySlot() {
        registry.count = 4;
        registry.gpsCount = 4;

        assertThatThrownBy(() -> useCase(Plan.FLEET, 6, 4).register("admin", vehicle("PBA-5", "111", "GT06", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxGpsVehicles", 4);
                });
        assertThat(useCase(Plan.FLEET, 0, 5).register("admin", vehicle("PBA-5", null, "PHONE", null)).plate())
                .isEqualTo("PBA-5");
    }

    @Test
    void plateInSameAccountAndImeiAnywhereMustBeNew() {
        registry.accountPlates.add(ACCOUNT + ":PBA-1");
        registry.accountPlates.add(OTHER_ACCOUNT + ":PBA-OTHER");
        registry.imeis.add("222");

        assertRejected(Plan.FLEET, vehicle("PBA-1", "111", "GT06", null), Reason.PLATE_TAKEN);
        assertRejected(Plan.FLEET, vehicle("PBA-2", "222", "GT06", null), Reason.IMEI_TAKEN);
        assertThat(useCase(Plan.FLEET).register("admin", vehicle("PBA-OTHER", "333", "GT06", null)).plate())
                .isEqualTo("PBA-OTHER");
    }

    @Test
    void driverFromAnotherAccountIsRejected() {
        assertRejected(Plan.FLEET, vehicle("PBA-1", "111", "GT06", UUID.randomUUID()), Reason.UNKNOWN_USER);
    }

    @Test
    void userWithoutAccountIsRejected() {
        RegisterVehicleUseCase useCase = new RegisterVehicleUseCase(subject -> Optional.empty(), registry, events::add);

        assertThatThrownBy(() -> useCase.register("nobody", vehicle("PBA-1", "111", "GT06", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        rejection -> assertThat(rejection.reason()).isEqualTo(Reason.NO_ACCOUNT));
    }

    private void assertRejected(Plan plan, NewVehicle vehicle, Reason reason) {
        assertThatThrownBy(() -> useCase(plan).register("admin", vehicle))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        rejection -> assertThat(rejection.reason()).isEqualTo(reason));
        assertThat(registry.saved).isEmpty();
    }

    @Test
    void rejectsDriverWhoAlreadyHasAVehicle() {
        useCase(Plan.FLEET).register("admin", vehicle("PBA-1", "111", "GT06", OWN_USER));

        assertThatThrownBy(() -> useCase(Plan.FLEET).register("admin", vehicle("PBA-2", "222", "GT06", OWN_USER)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        r -> assertThat(r.reason()).isEqualTo(Reason.ONE_VEHICLE_PER_DRIVER));
    }

    private RegisterVehicleUseCase useCase(Plan plan) {
        return useCase(plan, 0, 100);
    }

    private RegisterVehicleUseCase useCase(Plan plan, int phoneVehicles, int gpsVehicles) {
        Account account = new Account(ACCOUNT, plan, AccountStatus.ACTIVE, phoneVehicles, gpsVehicles);
        return new RegisterVehicleUseCase(subject -> Optional.of(account), registry, events::add);
    }

    private static NewVehicle vehicle(String plate, String imei, String type, UUID driverId) {
        return new NewVehicle(plate, VehicleType.TRUCK, "Hino", driverId, null, imei, type);
    }

    private static final class FakeRegistry implements VehicleRegistryPort {
        int count;
        int gpsCount;
        final Set<String> accountPlates = new HashSet<>();
        final Set<String> imeis = new HashSet<>();
        final List<VehicleSummary> saved = new ArrayList<>();

        @Override
        public <T> T withLockedAccount(UUID accountId, Supplier<T> work) {
            return work.get();
        }

        @Override
        public int countByAccount(UUID accountId) {
            return count;
        }

        @Override
        public int countGpsByAccount(UUID accountId, UUID excludeVehicleId) {
            return gpsCount;
        }

        @Override
        public boolean plateExistsInAccount(UUID accountId, String plate) {
            return accountPlates.contains(accountId + ":" + plate);
        }

        @Override
        public boolean plateExistsInAccountExcluding(UUID accountId, String plate, UUID excludeVehicleId) {
            return false;
        }

        @Override
        public boolean imeiExists(String imei) {
            return imeis.contains(imei);
        }

        @Override
        public boolean imeiExistsExcluding(String imei, UUID excludeVehicleId) {
            return false;
        }

        @Override
        public boolean isUserOfAccount(UUID userId, UUID accountId) {
            return OWN_USER.equals(userId) && ACCOUNT.equals(accountId);
        }

        @Override
        public boolean driverHasAnotherVehicle(UUID driverId, UUID excludeVehicleId) {
            return saved.stream().anyMatch(v -> driverId.equals(v.driverId()) && !v.id().equals(excludeVehicleId));
        }

        @Override
        public boolean existsInAccount(UUID vehicleId, UUID accountId) {
            return false;
        }

        @Override
        public VehicleSummary save(UUID accountId, NewVehicle v) {
            VehicleSummary summary = new VehicleSummary(UUID.randomUUID(), v.plate(), v.type(), v.model(),
                    v.driverId(), v.ownerId(),
                    new GpsDeviceInfo(v.imei(), v.deviceType(), v.installationStatus()));
            saved.add(summary);
            return summary;
        }

        @Override
        public VehicleSummary update(UUID accountId, UUID vehicleId, NewVehicle v) {
            throw new UnsupportedOperationException();
        }
    }
}
