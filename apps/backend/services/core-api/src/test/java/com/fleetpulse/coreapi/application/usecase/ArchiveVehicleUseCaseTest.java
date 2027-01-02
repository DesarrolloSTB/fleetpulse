package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.application.usecase.ArchiveVehicleUseCase.VehicleHasTripsException;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.audit.AuditEvent.Action;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArchiveVehicleUseCaseTest {
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID VEHICLE_ID = UUID.randomUUID();

    private final AccountPort accounts = mock();
    private final VehicleRegistryPort registry = mock();
    private final LiveStatePort liveState = mock();
    private final List<AuditEvent> events = new ArrayList<>();
    private final ArchiveVehicleUseCase useCase = new ArchiveVehicleUseCase(accounts, registry, liveState, events::add);

    @BeforeEach
    void setUpLock() {
        when(registry.withLockedAccount(org.mockito.ArgumentMatchers.eq(ACCOUNT_ID), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
    }

    @Test
    void archiveSucceedsDeletesLiveStateAndAudits() {
        when(accounts.findBySubject("adm")).thenReturn(Optional.of(account(Plan.FLEET, 5)));
        when(registry.existsInAccount(VEHICLE_ID, ACCOUNT_ID)).thenReturn(true);
        when(registry.hasBlockingTrips(VEHICLE_ID)).thenReturn(false);
        when(registry.archive(ACCOUNT_ID, VEHICLE_ID)).thenReturn(true);

        useCase.archive("adm", VEHICLE_ID);

        verify(liveState).deleteLiveState(VEHICLE_ID);
        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo(Action.VEHICLE_ARCHIVED);
            assertThat(e.targetId()).isEqualTo(VEHICLE_ID);
        });
    }

    @Test
    void archiveRejectsBlockingTripsAndMissingOrAlreadyArchivedVehicle() {
        when(accounts.findBySubject("adm")).thenReturn(Optional.of(account(Plan.FLEET, 5)));
        when(registry.existsInAccount(VEHICLE_ID, ACCOUNT_ID)).thenReturn(false);
        assertThatThrownBy(() -> useCase.archive("adm", VEHICLE_ID))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.VEHICLE_NOT_FOUND));

        when(registry.existsInAccount(VEHICLE_ID, ACCOUNT_ID)).thenReturn(true);
        when(registry.hasBlockingTrips(VEHICLE_ID)).thenReturn(true);
        assertThatThrownBy(() -> useCase.archive("adm", VEHICLE_ID))
                .isInstanceOf(VehicleHasTripsException.class);
    }

    @Test
    void archiveRejectsAnOpenSosAndChangesNothing() {
        when(accounts.findBySubject("adm")).thenReturn(Optional.of(account(Plan.FLEET, 5)));
        when(registry.existsInAccount(VEHICLE_ID, ACCOUNT_ID)).thenReturn(true);
        when(registry.hasOpenSos(VEHICLE_ID)).thenReturn(true);

        assertThatThrownBy(() -> useCase.archive("adm", VEHICLE_ID))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.VEHICLE_HAS_SOS));
        verify(registry, never()).archive(ACCOUNT_ID, VEHICLE_ID);
        assertThat(events).isEmpty();
    }

    @Test
    void restoreChecksPlanAndPaidCapacityAndAudits() {
        when(accounts.findBySubject("adm")).thenReturn(Optional.of(account(Plan.PERSONAL, 1)));
        when(registry.countByAccount(ACCOUNT_ID)).thenReturn(2);

        assertThatThrownBy(() -> useCase.restore("adm", VEHICLE_ID))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.PLAN_LIMIT_REACHED));

        when(accounts.findBySubject("adm")).thenReturn(Optional.of(account(Plan.FLEET, 5)));
        when(registry.countByAccount(ACCOUNT_ID)).thenReturn(2);
        when(registry.countGpsByAccount(ACCOUNT_ID, VEHICLE_ID)).thenReturn(1);
        var restored = new VehicleSummary(VEHICLE_ID, "A-001", VehicleType.TRUCK, "Hino",
                null, null, null, List.of(), new GpsDeviceInfo(null, "GT06", "PENDING"),
                null, 70, VehicleState.ACTIVE, null, null);
        when(registry.restore(ACCOUNT_ID, VEHICLE_ID)).thenReturn(Optional.of(restored));

        assertThatThrownBy(() -> useCase.restore("adm", VEHICLE_ID))
                .isInstanceOfSatisfying(VehicleRegistrationRejected.class,
                        e -> assertThat(e.details()).containsEntry("maxGpsVehicles", 1));
        assertThat(events).isEmpty();

        when(registry.countGpsByAccount(ACCOUNT_ID, VEHICLE_ID)).thenReturn(0);
        assertThat(useCase.restore("adm", VEHICLE_ID)).isEqualTo(restored);
        assertThat(events).singleElement().satisfies(e -> assertThat(e.action()).isEqualTo(Action.VEHICLE_RESTORED));
    }

    private static Account account(Plan plan, int paidVehicles) {
        return new Account(ACCOUNT_ID, plan, AccountStatus.ACTIVE, paidVehicles, 1);
    }
}
