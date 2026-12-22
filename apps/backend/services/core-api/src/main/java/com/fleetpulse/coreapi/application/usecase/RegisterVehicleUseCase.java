package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.IMEI_TAKEN;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.NO_ACCOUNT;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.ONE_VEHICLE_PER_DRIVER;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.PLAN_LIMIT_REACHED;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.PLATE_TAKEN;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.UNKNOWN_USER;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.audit.AuditEvent.Action;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Registers a vehicle in the account of the admin (FTW-116, FTW-192, US-03 #1 to #4). The account
 * comes from the user, never from the request, so nobody can add a vehicle to another account.
 */
public class RegisterVehicleUseCase {
    private final Consumer<AuditEvent> audit;
    private final AccountPort accounts;
    private final VehicleRegistryPort registry;

    public RegisterVehicleUseCase(AccountPort accounts, VehicleRegistryPort registry,
            Consumer<AuditEvent> audit) {
        this.audit = audit;
        this.accounts = accounts;
        this.registry = registry;
    }

    public VehicleSummary register(String subject, NewVehicle vehicle) {
        Account initial = accounts.findBySubject(subject)
                .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
        VehicleSummary saved = registry.withLockedAccount(initial.id(), () -> {
            Account account = accounts.findBySubject(subject)
                    .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
            Plan plan = account.plan();
            if (!driverAndOwnerBelongTo(registry, account.id(), vehicle)) {
                throw new VehicleRegistrationRejected(UNKNOWN_USER);
            }
            if (vehicle.driverId() != null && registry.driverHasAnotherVehicle(vehicle.driverId(), null)) {
                throw new VehicleRegistrationRejected(ONE_VEHICLE_PER_DRIVER);
            }
            int vehicleCount = registry.countByAccount(account.id());
            if (!plan.allowsAnotherVehicle(vehicleCount)) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxVehicles", plan.maxVehicles().getAsInt()));
            }
            if (vehicleCount >= account.paidVehicles()) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxVehicles", account.paidVehicles()));
            }
            if (vehicle.isGps() && registry.countGpsByAccount(account.id(), null) >= account.gpsVehicles()) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxGpsVehicles", account.gpsVehicles()));
            }
            if (registry.plateExistsInAccount(account.id(), vehicle.plate(), null)) {
                throw new VehicleRegistrationRejected(PLATE_TAKEN);
            }
            if (vehicle.hasImei() && registry.imeiExists(vehicle.imei(), null)) {
                throw new VehicleRegistrationRejected(IMEI_TAKEN);
            }
            return registry.save(account.id(), vehicle);
        });
        audit.accept(AuditEvent.of(initial.id(), subject, Action.VEHICLE_CREATED, saved.id()));
        return saved;
    }

    static boolean driverAndOwnerBelongTo(VehicleRegistryPort registry, UUID accountId, NewVehicle vehicle) {
        return Stream.of(vehicle.driverId(), vehicle.ownerId())
                .filter(Objects::nonNull)
                .allMatch(userId -> registry.isUserOfAccount(userId, accountId));
    }
}
