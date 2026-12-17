package com.fleetpulse.coreapi.domain.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NewVehicleTest {

    @Test
    void onlyTheCustomerDeviceIsAlreadyInstalled() {
        assertThat(withOwnership("CUSTOMER").installationStatus()).isEqualTo("INSTALLED");
        assertThat(withOwnership("BOUGHT").installationStatus()).isEqualTo("PENDING");
        assertThat(withOwnership("RENTED").installationStatus()).isEqualTo("PENDING");
    }

    private static NewVehicle withOwnership(String ownership) {
        return new NewVehicle("PBA-1234", "Hino", null, null, "350000000000009", "COBAN", ownership);
    }
}
