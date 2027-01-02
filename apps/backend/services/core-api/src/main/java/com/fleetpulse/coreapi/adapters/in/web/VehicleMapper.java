package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.model.DeviceReport;
import com.fleetpulse.coreapi.adapters.in.web.api.model.GpsDevice;
import com.fleetpulse.coreapi.adapters.in.web.api.model.LiveState;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Movement;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Signal;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Vehicle;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleDevices;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleState;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleUpdateInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleType;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ZoneStay;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Maps the vehicle domain to the generated contract models and back. */
final class VehicleMapper {

    private VehicleMapper() {
    }

    static Vehicle toVehicle(VehicleWithLiveState item) {
        var vehicle = item.vehicle();
        return new Vehicle(vehicle.plate(), VehicleType.fromValue(vehicle.type().name()),
                vehicle.model(), toDevice(vehicle.device()))
                .id(vehicle.id())
                .state(VehicleState.fromValue(vehicle.state().name()))
                .archivedAt(vehicle.archivedAt() == null ? null : vehicle.archivedAt().atOffset(ZoneOffset.UTC))
                .driverId(vehicle.driverId())
                .driverName(vehicle.driverName())
                .driverPhone(vehicle.driverPhone())
                .ownerIds(vehicle.ownerIds())
                .watch(vehicle.watchSince() != null)
                .watchSince(vehicle.watchSince() == null ? null : vehicle.watchSince().atOffset(ZoneOffset.UTC))
                .speedLimit(vehicle.speedLimit())
                .live(toLiveState(item.live()))
                .devices(devices(item.devices()))
                .zone(vehicle.zone() == null ? null
                        : new ZoneStay(vehicle.zone().name(), vehicle.zone().since().atOffset(ZoneOffset.UTC)));
    }

    static @Nullable LiveState toLiveState(com.fleetpulse.coreapi.domain.vehicle.@Nullable LiveState live) {
        return live == null ? null : new LiveState(BigDecimal.valueOf(live.lat()), BigDecimal.valueOf(live.lon()),
                live.recordedAt().atOffset(ZoneOffset.UTC))
                .speed(decimal(live.speed()))
                .heading(decimal(live.heading()))
                .ignition(live.ignition())
                .battery(live.battery())
                .powered(live.powered())
                .gpsSignal(signal(live.gpsSignal()))
                .mobileSignal(signal(live.mobileSignal()))
                .movement(movement(live.movement()))
                .online(live.online())
                .stoppedAt(live.stoppedAt() == null ? null : live.stoppedAt().atOffset(ZoneOffset.UTC))
                .status(LiveState.StatusEnum.fromValue(live.status().name()));
    }

    private static @Nullable VehicleDevices devices(
            com.fleetpulse.coreapi.domain.vehicle.@Nullable VehicleDevices devices) {
        return devices == null ? null : new VehicleDevices(devices.phoneGivesLocation())
                .gps(report(devices.gps()))
                .phone(report(devices.phone()))
                .phoneWithVehicle(devices.phone() == null ? null : devices.phoneWithVehicle());
    }

    private static @Nullable DeviceReport report(
            com.fleetpulse.coreapi.domain.vehicle.@Nullable DeviceReport report) {
        return report == null ? null : new DeviceReport(report.on(), report.lastAt().atOffset(ZoneOffset.UTC));
    }

    private static @Nullable Movement movement(com.fleetpulse.coreapi.domain.vehicle.@Nullable Movement movement) {
        return movement == null ? null
                : new Movement(movement.moving()).since(movement.since().atOffset(ZoneOffset.UTC));
    }

    static NewVehicle toNewVehicle(VehicleInput input) {
        GpsDevice device = input.getDevice();
        return new NewVehicle(
                input.getPlate(),
                com.fleetpulse.coreapi.domain.vehicle.VehicleType.valueOf(input.getType().getValue()),
                input.getModel(),
                input.getDriverId(),
                owners(input.getOwnerIds()),
                device.getImei(),
                device.getType().getValue());
    }

    static NewVehicle toUpdatedVehicle(VehicleUpdateInput input) {
        GpsDevice device = input.getDevice();
        return new NewVehicle(
                input.getPlate(),
                com.fleetpulse.coreapi.domain.vehicle.VehicleType.valueOf(input.getType().getValue()),
                input.getModel(),
                input.getDriverId(),
                owners(input.getOwnerIds()),
                device.getImei(),
                device.getType().getValue(),
                input.getSpeedLimit());
    }

    private static GpsDevice toDevice(GpsDeviceInfo device) {
        return new GpsDevice(GpsDevice.TypeEnum.fromValue(device.type()))
                .imei(device.imei())
                .installationStatus(GpsDevice.InstallationStatusEnum.fromValue(device.installationStatus()));
    }

    private static @Nullable Signal signal(com.fleetpulse.coreapi.domain.vehicle.@Nullable Signal signal) {
        return signal == null ? null : Signal.fromValue(signal.name());
    }

    private static @Nullable BigDecimal decimal(@Nullable Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    /** A client can send null, and an empty or a repeated id. */
    private static List<UUID> owners(@Nullable List<UUID> ids) {
        return ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
    }
}
