package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.model.GpsDevice;
import com.fleetpulse.coreapi.adapters.in.web.api.model.LiveState;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Vehicle;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleInput;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;

/** Maps the vehicle domain to the generated contract models and back. */
final class VehicleMapper {

    private VehicleMapper() {
    }

    static Vehicle toVehicle(VehicleWithLiveState item) {
        var vehicle = item.vehicle();
        return new Vehicle(vehicle.plate(), vehicle.model(), toDevice(vehicle.device()))
                .id(vehicle.id())
                .driverId(vehicle.driverId())
                .ownerId(vehicle.ownerId())
                .live(toLiveState(item.live()));
    }

    static @Nullable LiveState toLiveState(com.fleetpulse.coreapi.domain.vehicle.@Nullable LiveState live) {
        return live == null ? null : new LiveState(BigDecimal.valueOf(live.lat()), BigDecimal.valueOf(live.lon()),
                live.recordedAt().atOffset(ZoneOffset.UTC))
                .speed(decimal(live.speed()))
                .heading(decimal(live.heading()))
                .ignition(live.ignition())
                .online(live.online())
                .status(LiveState.StatusEnum.fromValue(live.status().name()));
    }

    static NewVehicle toNewVehicle(VehicleInput input) {
        GpsDevice device = input.getDevice();
        return new NewVehicle(input.getPlate(), input.getModel(), input.getDriverId(), input.getOwnerId(),
                device.getImei(), device.getType().getValue(), device.getOwnership().getValue());
    }

    private static GpsDevice toDevice(GpsDeviceInfo device) {
        return new GpsDevice(device.imei(), GpsDevice.TypeEnum.fromValue(device.type()),
                GpsDevice.OwnershipEnum.fromValue(device.ownership()))
                .installationStatus(GpsDevice.InstallationStatusEnum.fromValue(device.installationStatus()));
    }

    private static @Nullable BigDecimal decimal(@Nullable Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }
}
