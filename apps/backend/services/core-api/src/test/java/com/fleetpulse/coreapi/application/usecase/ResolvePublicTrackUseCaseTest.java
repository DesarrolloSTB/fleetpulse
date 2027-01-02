package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.PrivateTrackPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkGoneException;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.LinkNotFoundException;
import com.fleetpulse.coreapi.domain.tracking.PrivateLink;
import com.fleetpulse.coreapi.domain.tracking.PrivateTrack;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class ResolvePublicTrackUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final UUID VEHICLE = UUID.randomUUID();
    private static final LiveState LIVE =
            new LiveState(-0.22, -78.49, 40.0, 90.0, null, NOW, true, VehicleStatus.ONLINE, null, NOW,
                    null, null, null, null, null);

    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final PrivateTrack DETAILS = new PrivateTrack("Carlos M.", "0990000002", NOW, true, null);
    private static final PrivateTrackPort PRIVATE = new PrivateTrackPort() {
        @Override
        public PrivateTrack find(UUID vehicleId) {
            return DETAILS;
        }

        @Override
        public Optional<String> route(UUID vehicleId, RouteStatus status) {
            return Optional.of(status.name());
        }
    };
    /** One place two days ago and one two hours ago, then a stop of two positions and one more place. */
    private static final VehicleHistoryPort HISTORY = new VehicleHistoryPort() {
        private final List<HistoryPoint> points = List.of(at(-0.05, 172_800), at(-0.1, 7_200), at(-0.2, 50), at(-0.2001, 40), at(-0.3, 30));

        @Override
        public List<HistoryPoint> read(UUID account, UUID vehicle, Instant from, Instant to, Instant now, int limit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void stream(UUID account, UUID vehicle, Instant from, Instant to, Instant now, Consumer<HistoryPoint> consumer) {
            assertThat(account).isEqualTo(ACCOUNT);
            points.stream().filter(point -> !point.recordedAt().isBefore(from)).forEach(consumer);
        }

        private static HistoryPoint at(double lat, long secondsAgo) {
            return new HistoryPoint(BigDecimal.valueOf(lat), BigDecimal.valueOf(-78.49), NOW.minusSeconds(secondsAgo), null, null, null);
        }
    };

    private static ResolvePublicTrackUseCase useCase(ShareLink link) {
        return new ResolvePublicTrackUseCase(
                token -> "known".equals(token) ? Optional.ofNullable(link) : Optional.empty(),
                (id, now) -> id.equals(VEHICLE) ? Optional.of(LIVE) : Optional.empty(),
                PRIVATE, HISTORY, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static ShareLink privateLink(Instant createdAt) {
        return new ShareLink("VEHICLE", VEHICLE, "A-001", VehicleType.TRUCK, null, NOW.plusSeconds(3600), false, null, null, null,
                new PrivateLink(ACCOUNT, createdAt, false));
    }

    @Test
    void returnsTheLinkAndTheLiveStateOfAValidLink() {
        ShareLink link = new ShareLink("VEHICLE", VEHICLE, "A-001", VehicleType.TRUCK, null, NOW.plusSeconds(3600), false);

        ResolvePublicTrackUseCase.PublicTrack track = useCase(link).execute("known");

        assertThat(track.link()).isEqualTo(link);
        assertThat(track.live()).isEqualTo(LIVE);
        assertThat(track.details()).isNull();
    }

    @Test
    void aPrivateLinkHasTheDriverAndTheTripOfNowAndTheNextOne() {
        var useCase = useCase(privateLink(NOW.minusSeconds(60)));

        assertThat(useCase.execute("known").details()).isEqualTo(DETAILS);
        assertThat(useCase.route("known", false)).isEqualTo("ACTIVE");
        assertThat(useCase.route("known", true)).isEqualTo("PLANNED");
    }

    @Test
    void theLinkOfACustomerNeverSaysThatThereIsANextTrip() {
        var useCase = useCase(new ShareLink("TRIP", VEHICLE, "A-001", VehicleType.TRUCK, "ACTIVE", NOW.plusSeconds(3600), false,
                NOW, null, "{}", null));

        assertThat(useCase.route("known", false)).isEqualTo("{}");
        assertThatThrownBy(() -> useCase.route("known", true)).isInstanceOf(LinkNotFoundException.class);
        assertThatThrownBy(() -> useCase.way("known")).isInstanceOf(LinkNotFoundException.class);
    }

    @Test
    void theWayStartsWhenTheLinkWasCreatedAndHasAtMostOneDay() {
        assertThat(useCase(privateLink(NOW.minusSeconds(60))).way("known").coordinates())
                .containsExactly(List.of(-78.49, -0.2), List.of(-78.49, -0.3));
        assertThat(useCase(privateLink(NOW.minus(Duration.ofDays(3)))).way("known").coordinates())
                .containsExactly(List.of(-78.49, -0.1), List.of(-78.49, -0.2), List.of(-78.49, -0.3));
    }

    @Test
    void aPositionFromBeforeTheRouteOfTheCustomerIsHidden() {
        assertThat(trackOfRouteStartedAt(NOW).live()).isEqualTo(LIVE);
        assertThat(trackOfRouteStartedAt(NOW.plusSeconds(1)).live()).isNull();
    }

    private static ResolvePublicTrackUseCase.PublicTrack trackOfRouteStartedAt(Instant start) {
        return useCase(new ShareLink("TRIP", VEHICLE, "A-001", VehicleType.TRUCK, "ACTIVE", NOW.plusSeconds(3600), false, start, null, "{}", null))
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
                PRIVATE, HISTORY,
                Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> useCase.execute("known"))
                .isInstanceOfSatisfying(LinkGoneException.class,
                        error -> assertThat(error.reason()).isEqualTo(ShareLink.Unavailable.LINK_EXPIRED));
    }
}
