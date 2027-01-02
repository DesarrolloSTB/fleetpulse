package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class NewVehicleTest {

    @Test
    void installationStatusIsPendingWithoutImeiAndInstalledWithImei() {
        assertThat(withImei(null).installationStatus()).isEqualTo("PENDING");
        assertThat(withImei("   ").installationStatus()).isEqualTo("PENDING");
        assertThat(withImei("350000000000009").installationStatus()).isEqualTo("INSTALLED");
    }

    private static NewVehicle withImei(String imei) {
        return new NewVehicle("PBA-1234", VehicleType.TRUCK, "Hino", null, List.of(), imei, "GT06");
    }
}
