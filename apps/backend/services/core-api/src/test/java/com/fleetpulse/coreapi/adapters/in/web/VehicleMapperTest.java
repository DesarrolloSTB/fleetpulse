package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.adapters.in.web.api.model.GpsDevice;
import com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleInput;
import com.fleetpulse.coreapi.domain.vehicle.DeviceReport;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDevices;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class VehicleMapperTest {
    private static final Instant NOW = Instant.parse("2026-12-28T16:00:00Z");

    @Test
    void sendsTheTwoDevicesOfAVehicle() {
        var phone = new DeviceReport(NOW.minusSeconds(60), true);
        var devices = devices(new VehicleDevices(new DeviceReport(NOW, false), phone, true, true));

        assertThat(devices.getGps().getOn()).isFalse();
        assertThat(devices.getGps().getLastAt()).isEqualTo(NOW.atOffset(ZoneOffset.UTC));
        assertThat(devices.getPhone().getOn()).isTrue();
        assertThat(devices.getPhoneWithVehicle()).isTrue();
        assertThat(devices.getPhoneGivesLocation()).isTrue();
    }

    @Test
    void aPhoneThatIsOffIsNeitherWithTheVehicleNorAway() {
        var devices = devices(new VehicleDevices(new DeviceReport(NOW, true), null, false, false));

        assertThat(devices.getPhone()).isNull();
        assertThat(devices.getPhoneWithVehicle()).isNull();
        assertThat(devices(null)).isNull();
    }

    @Test
    void readsTheOwnersWithoutEmptyOrRepeatedIds() {
        UUID owner = UUID.randomUUID();
        var input = new VehicleInput("ABC-1234", com.fleetpulse.coreapi.adapters.in.web.api.model.VehicleType.TRUCK, "Actros",
                new GpsDevice(GpsDevice.TypeEnum.GT06));

        assertThat(VehicleMapper.toNewVehicle(input.ownerIds(null)).ownerIds()).isEmpty();
        assertThat(VehicleMapper.toNewVehicle(input.ownerIds(Arrays.asList(owner, null, owner))).ownerIds()).containsExactly(owner);
    }

    private static com.fleetpulse.coreapi.adapters.in.web.api.model.@Nullable VehicleDevices devices(
            @Nullable VehicleDevices devices) {
        var truck = new VehicleSummary(UUID.randomUUID(), "ABC-1234", VehicleType.TRUCK, "Actros", null, List.of(),
                new GpsDeviceInfo("111", "GT06", "INSTALLED"));
        return VehicleMapper.toVehicle(new VehicleWithLiveState(truck, null, devices)).getDevices();
    }
}
