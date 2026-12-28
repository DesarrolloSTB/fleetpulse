package com.fleetpulse.coreapi.domain.tracking;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShareLinkTest {
    private static final Instant EXPIRES = Instant.parse("2026-12-10T18:00:00Z");

    private static ShareLink link(String tripStatus, boolean revoked) {
        return new ShareLink("TRIP", UUID.randomUUID(), "A-001", VehicleType.TRUCK, tripStatus, EXPIRES, revoked);
    }

    @Test
    void isAvailableUntilTheInstantBeforeExpiry() {
        assertThat(link("ACTIVE", false).unavailableAt(EXPIRES.minusMillis(1))).isNull();
    }

    @Test
    void expiresExactlyAtExpiresAt() {
        assertThat(link("ACTIVE", false).unavailableAt(EXPIRES)).isEqualTo(ShareLink.Unavailable.LINK_EXPIRED);
    }

    @Test
    void revocationWinsOverExpiryAndEndedTrip() {
        assertThat(link("ENDED", true).unavailableAt(EXPIRES.plusSeconds(60)))
                .isEqualTo(ShareLink.Unavailable.LINK_REVOKED);
    }

    @Test
    void anEndedTripClosesALinkThatHasNotExpired() {
        assertThat(link("ENDED", false).unavailableAt(EXPIRES.minusSeconds(60)))
                .isEqualTo(ShareLink.Unavailable.TRIP_ENDED);
    }

    @Test
    void aVehicleLinkHasNoTripStatus() {
        ShareLink vehicleLink = new ShareLink("VEHICLE", UUID.randomUUID(), "A-001", VehicleType.TRUCK, null, EXPIRES, false);
        assertThat(vehicleLink.unavailableAt(EXPIRES.minusSeconds(60))).isNull();
    }
}
