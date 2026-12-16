package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FTW-116: rules of US-03 #1 to #4 with an in-memory registry. */
class RegisterVehicleUseCaseTest {

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID OWN_USER = UUID.randomUUID();

    private final FakeRegistry registry = new FakeRegistry();

    @Test
    void savesACobanVehicleInTheAccountOfTheAdmin() {
        VehicleSummary saved = useCase(Plan.FLEET).register("admin", vehicle("PBA-1", "111", "COBAN", OWN_USER));

        assertThat(saved.plate()).isEqualTo("PBA-1");
        assertThat(saved.device().installationStatus()).isEqualTo("PENDING");
        assertThat(registry.saved).containsExactly(saved);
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

        assertThatThrownBy(() -> useCase(Plan.FLEET).register("admin", vehicle("PBA-1", "111", "COBAN", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxVehicles", 25);
                });
        assertThat(registry.saved).isEmpty();
    }

    @Test
    void businessAccountCannotAddA101stVehicle() {
        registry.count = 100;

        assertThatThrownBy(() -> useCase(Plan.BUSINESS).register("admin", vehicle("PBA-1", "111", "COBAN", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class, rejection -> {
                    assertThat(rejection.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED);
                    assertThat(rejection.details()).containsEntry("maxVehicles", 100);
                });
        assertThat(registry.saved).isEmpty();
    }

    @Test
    void fleetAccountNeedsACoban() {
        assertRejected(Plan.FLEET, vehicle("PBA-1", "111", "PHONE", null), Reason.DEVICE_NOT_ALLOWED);
    }

    @Test
    void plateAndImeiMustBeNew() {
        registry.plates.add("PBA-1");
        registry.imeis.add("222");

        assertRejected(Plan.FLEET, vehicle("PBA-1", "111", "COBAN", null), Reason.PLATE_TAKEN);
        assertRejected(Plan.FLEET, vehicle("PBA-2", "222", "COBAN", null), Reason.IMEI_TAKEN);
    }

    @Test
    void driverFromAnotherAccountIsRejected() {
        assertRejected(Plan.FLEET, vehicle("PBA-1", "111", "COBAN", UUID.randomUUID()), Reason.UNKNOWN_USER);
    }

    @Test
    void userWithoutAccountIsRejected() {
        RegisterVehicleUseCase useCase = new RegisterVehicleUseCase(subject -> Optional.empty(), registry);

        assertThatThrownBy(() -> useCase.register("nobody", vehicle("PBA-1", "111", "COBAN", null)))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        rejection -> assertThat(rejection.reason()).isEqualTo(Reason.NO_ACCOUNT));
    }

    private void assertRejected(Plan plan, NewVehicle vehicle, Reason reason) {
        assertThatThrownBy(() -> useCase(plan).register("admin", vehicle))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        rejection -> assertThat(rejection.reason()).isEqualTo(reason));
        assertThat(registry.saved).isEmpty();
    }

    private RegisterVehicleUseCase useCase(Plan plan) {
        Account account = new Account(ACCOUNT, plan, AccountStatus.ACTIVE);
        return new RegisterVehicleUseCase(subject -> Optional.of(account), registry);
    }

    private static NewVehicle vehicle(String plate, String imei, String type, UUID driverId) {
        return new NewVehicle(plate, "Hino", driverId, null, imei, type, "BOUGHT");
    }

    private static final class FakeRegistry implements VehicleRegistryPort {
        int count;
        final Set<String> plates = new HashSet<>();
        final Set<String> imeis = new HashSet<>();
        final List<VehicleSummary> saved = new ArrayList<>();

        @Override
        public int countByAccount(UUID accountId) {
            return count;
        }

        @Override
        public boolean plateExists(String plate) {
            return plates.contains(plate);
        }

        @Override
        public boolean imeiExists(String imei) {
            return imeis.contains(imei);
        }

        @Override
        public boolean isUserOfAccount(UUID userId, UUID accountId) {
            return OWN_USER.equals(userId) && ACCOUNT.equals(accountId);
        }

        @Override
        public VehicleSummary save(UUID accountId, NewVehicle v) {
            VehicleSummary summary = new VehicleSummary(UUID.randomUUID(), v.plate(), v.model(), v.driverId(),
                    v.ownerId(), new GpsDeviceInfo(v.imei(), v.deviceType(), v.ownership(), v.installationStatus()));
            saved.add(summary);
            return summary;
        }
    }
}
