package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.IMEI_TAKEN;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.NO_ACCOUNT;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.ONE_VEHICLE_PER_DRIVER;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.PLATE_TAKEN;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.PLAN_LIMIT_REACHED;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.UNKNOWN_USER;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.VEHICLE_NOT_FOUND;
import static com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected.Reason.WATCH_NEEDS_GPS;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.account.Account;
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
 * Updates an existing vehicle in the admin's account (FTW-192, PUT /v1/vehicles/{id}).
 */
public class UpdateVehicleUseCase {
    private final Consumer<AuditEvent> audit;
    private final AccountPort accounts;
    private final VehicleRegistryPort registry;

    public UpdateVehicleUseCase(AccountPort accounts, VehicleRegistryPort registry,
            Consumer<AuditEvent> audit) {
        this.audit = audit;
        this.accounts = accounts;
        this.registry = registry;
    }

    public VehicleSummary update(String subject, UUID vehicleId, NewVehicle vehicle) {
        Account initial = accounts.findBySubject(subject)
                .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
        VehicleSummary saved = registry.withLockedAccount(initial.id(), () -> {
            Account account = accounts.findBySubject(subject)
                    .orElseThrow(() -> new VehicleRegistrationRejected(NO_ACCOUNT));
            if (!registry.existsInAccount(vehicleId, account.id())) {
                throw new VehicleRegistrationRejected(VEHICLE_NOT_FOUND);
            }
            if (!driverAndOwnerBelongTo(account, vehicle)) {
                throw new VehicleRegistrationRejected(UNKNOWN_USER);
            }
            if (vehicle.driverId() != null && registry.driverHasAnotherVehicle(vehicle.driverId(), vehicleId)) {
                throw new VehicleRegistrationRejected(ONE_VEHICLE_PER_DRIVER);
            }
            if (vehicle.isGps() && registry.countGpsByAccount(account.id(), vehicleId) >= account.gpsVehicles()) {
                throw new VehicleRegistrationRejected(PLAN_LIMIT_REACHED,
                        Map.of("maxGpsVehicles", account.gpsVehicles()));
            }
            if (registry.plateExistsInAccountExcluding(account.id(), vehicle.plate(), vehicleId)) {
                throw new VehicleRegistrationRejected(PLATE_TAKEN);
            }
            if (vehicle.hasImei() && registry.imeiExistsExcluding(vehicle.imei(), vehicleId)) {
                throw new VehicleRegistrationRejected(IMEI_TAKEN);
            }
            if (Boolean.TRUE.equals(vehicle.watch()) && !"GT06".equals(vehicle.deviceType())) {
                throw new VehicleRegistrationRejected(WATCH_NEEDS_GPS);
            }
            return registry.update(account.id(), vehicleId, vehicle);
        });
        audit.accept(AuditEvent.of(initial.id(), subject, Action.VEHICLE_UPDATED, saved.id()));
        return saved;
    }

    private boolean driverAndOwnerBelongTo(Account account, NewVehicle vehicle) {
        return Stream.of(vehicle.driverId(), vehicle.ownerId())
                .filter(Objects::nonNull)
                .allMatch(userId -> registry.isUserOfAccount(userId, account.id()));
    }
}
