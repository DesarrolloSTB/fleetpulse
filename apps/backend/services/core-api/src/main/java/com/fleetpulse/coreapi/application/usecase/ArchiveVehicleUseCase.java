package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.NO_ACCOUNT;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.PLAN_LIMIT_REACHED;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.VEHICLE_HAS_SOS;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.VEHICLE_NOT_FOUND;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.audit.AuditEvent.Action;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Archives and restores vehicles of the admin's account (FTW-203, US-03 #6). */
public class ArchiveVehicleUseCase {
    private final Consumer<AuditEvent> audit;
    private final AccountPort accounts;
    private final VehicleRegistryPort registry;
    private final LiveStatePort liveState;

    public ArchiveVehicleUseCase(
            AccountPort accounts,
            VehicleRegistryPort registry,
            LiveStatePort liveState,
            Consumer<AuditEvent> audit) {
        this.accounts = accounts;
        this.registry = registry;
        this.liveState = liveState;
        this.audit = audit;
    }

    public void archive(String subject, UUID vehicleId) {
        Account initial = accounts.findBySubject(subject)
                .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
        registry.withLockedAccount(initial.id(), () -> {
            Account account = accounts.findBySubject(subject)
                    .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
            if (!registry.existsInAccount(vehicleId, account.id())) {
                throw new VehicleRegistrationRejected(VEHICLE_NOT_FOUND);
            }
            if (registry.hasBlockingTrips(vehicleId)) {
                throw new VehicleHasTripsException();
            }
            if (registry.hasOpenSos(vehicleId)) {
                throw new VehicleRegistrationRejected(VEHICLE_HAS_SOS);
            }
            if (!registry.archive(account.id(), vehicleId)) {
                throw new VehicleRegistrationRejected(VEHICLE_NOT_FOUND);
            }
            return null;
        });
        liveState.deleteLiveState(vehicleId);
        audit.accept(AuditEvent.of(initial.id(), subject, Action.VEHICLE_ARCHIVED, vehicleId));
    }

    public VehicleSummary restore(String subject, UUID vehicleId) {
        Account initial = accounts.findBySubject(subject)
                .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
        VehicleSummary restored = registry.withLockedAccount(initial.id(), () -> {
            Account account = accounts.findBySubject(subject)
                    .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
            Plan plan = account.plan();
            int vehicleCount = registry.countByAccount(account.id());
            if (!plan.allowsAnotherVehicle(vehicleCount)) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxVehicles", plan.maxVehicles().getAsInt()));
            }
            if (vehicleCount >= account.paidVehicles()) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxVehicles", account.paidVehicles()));
            }
            VehicleSummary vehicle = registry.restore(account.id(), vehicleId)
                    .orElseThrow(() -> new VehicleRegistrationRejected(VEHICLE_NOT_FOUND));
            // Only the restored row knows its device type; a rejection here rolls the restore back.
            if (!"PHONE".equals(vehicle.device().type())
                    && registry.countGpsByAccount(account.id(), vehicleId) >= account.gpsVehicles()) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxGpsVehicles", account.gpsVehicles()));
            }
            return vehicle;
        });
        audit.accept(AuditEvent.of(initial.id(), subject, Action.VEHICLE_RESTORED, restored.id()));
        return restored;
    }

    public static final class VehicleHasTripsException extends RuntimeException {
        public VehicleHasTripsException() {
            super("VEHICLE_HAS_TRIPS");
        }
    }
}
