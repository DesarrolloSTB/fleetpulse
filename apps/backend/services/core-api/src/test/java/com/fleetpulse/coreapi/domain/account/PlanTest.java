package com.fleetpulse.coreapi.domain.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** FTW-116: limits of Confluence 1.4 (US-03 #3, US-07 #2). */
class PlanTest {

    @Test
    void personalAllowsThreeVehicles() {
        assertThat(Plan.PERSONAL.allowsAnotherVehicle(2)).isTrue();
        assertThat(Plan.PERSONAL.allowsAnotherVehicle(3)).isFalse();
    }

    @Test
    void fleetAllowsTwentyFiveVehicles() {
        assertThat(Plan.FLEET.allowsAnotherVehicle(24)).isTrue();
        assertThat(Plan.FLEET.allowsAnotherVehicle(25)).isFalse();
    }

    @Test
    void businessAllowsOneHundredVehicles() {
        assertThat(Plan.BUSINESS.allowsAnotherVehicle(99)).isTrue();
        assertThat(Plan.BUSINESS.allowsAnotherVehicle(100)).isFalse();
    }

    @Test
    void historyDaysFollowThePlan() {
        assertThat(Plan.PERSONAL.historyDays()).isEqualTo(7);
        assertThat(Plan.FLEET.historyDays()).isEqualTo(30);
        assertThat(Plan.BUSINESS.historyDays()).isEqualTo(90);
    }

    @Test
    void pricesAndSignupVehicleLimitsFollowThePlan() {
        assertThat(Plan.PERSONAL.phoneMonthlyPrice()).isEqualByComparingTo("4");
        assertThat(Plan.PERSONAL.gpsMonthlyPrice()).isEqualByComparingTo("8");
        assertThat(Plan.FLEET.phoneMonthlyPrice()).isEqualByComparingTo("8");
        assertThat(Plan.FLEET.gpsMonthlyPrice()).isEqualByComparingTo("12");
        assertThat(Plan.BUSINESS.phoneMonthlyPrice()).isEqualByComparingTo("11");
        assertThat(Plan.BUSINESS.gpsMonthlyPrice()).isEqualByComparingTo("15");

        assertThat(Plan.PERSONAL.allowsVehicleCount(0)).isFalse();
        assertThat(Plan.PERSONAL.allowsVehicleCount(3)).isTrue();
        assertThat(Plan.PERSONAL.allowsVehicleCount(4)).isFalse();
        assertThat(Plan.FLEET.allowsVehicleCount(25)).isTrue();
        assertThat(Plan.FLEET.allowsVehicleCount(26)).isFalse();
        assertThat(Plan.BUSINESS.allowsVehicleCount(100)).isTrue();
        assertThat(Plan.BUSINESS.allowsVehicleCount(101)).isFalse();
    }
}
