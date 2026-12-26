package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkGoneException;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkNotFoundException;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResolvePublicTrackUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final LiveState LIVE =
            new LiveState(-0.22, -78.49, 40.0, 90.0, null, NOW, true, VehicleStatus.ONLINE, null, NOW,
                    null, null, null, null, null);

    private static ResolvePublicTrackUseCase useCase(ShareLink link) {
        return new ResolvePublicTrackUseCase(
                token -> "known".equals(token) ? Optional.ofNullable(link) : Optional.empty(),
                (id, now) -> id.equals(VEHICLE) ? Optional.of(LIVE) : Optional.empty(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void returnsTheLinkAndTheLiveStateOfAValidLink() {
        ShareLink link = new ShareLink("VEHICLE", VEHICLE, "A-001", VehicleType.TRUCK, null, NOW.plusSeconds(3600), false);

        ResolvePublicTrackUseCase.PublicTrack track = useCase(link).execute("known");

        assertThat(track.link()).isEqualTo(link);
        assertThat(track.live()).isEqualTo(LIVE);
    }

    @Test
    void aPositionFromBeforeTheRouteOfTheCustomerIsHidden() {
        assertThat(trackOfRouteStartedAt(NOW).live()).isEqualTo(LIVE);
        assertThat(trackOfRouteStartedAt(NOW.plusSeconds(1)).live()).isNull();
    }

    private static ResolvePublicTrackUseCase.PublicTrack trackOfRouteStartedAt(Instant start) {
        return useCase(new ShareLink("TRIP", VEHICLE, "A-001", VehicleType.TRUCK, "ACTIVE", NOW.plusSeconds(3600), false, start, null, "{}"))
                .execute("known");
    }

    @Test
    void unknownTokenIsNotFound() {
        assertThatThrownBy(() -> useCase(null).execute("other")).isInstanceOf(LinkNotFoundException.class);
    }

    @Test
    void expiredLinkIsGoneAndNeverReadsTheLiveState() {
        ShareLink link = new ShareLink("VEHICLE", VEHICLE, "A-001", VehicleType.TRUCK, null, NOW, false);
        ResolvePublicTrackUseCase useCase = new ResolvePublicTrackUseCase(
                token -> Optional.of(link),
                (id, now) -> {
                    throw new AssertionError("live state must not be read for an expired link");
                },
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> useCase.execute("known"))
                .isInstanceOfSatisfying(LinkGoneException.class,
                        error -> assertThat(error.reason()).isEqualTo(ShareLink.Unavailable.LINK_EXPIRED));
    }
}
