package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.PrivateTrackPort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.tracking.PrivateLink;
import com.fleetpulse.coreapi.domain.tracking.PrivateTrack;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Opens a tracking link (FTW-73): only a known, unrevoked, unexpired link shows the vehicle. The link of a customer shows one
 * trip, and a private link shows the vehicle with its driver and its trip of now (FTW-346).
 */
public class ResolvePublicTrackUseCase {
    private static final Duration LONGEST_WAY = Duration.ofHours(24);
    /** Enough to draw the way well, and a parked vehicle adds nothing. */
    private static final int STEP_METRES = 100;

    private final ShareLinkPort shareLinks;
    private final LiveStatePort liveStatePort;
    private final PrivateTrackPort privateTracks;
    private final VehicleHistoryPort history;
    private final Clock clock;

    public ResolvePublicTrackUseCase(ShareLinkPort shareLinks, LiveStatePort liveStatePort, PrivateTrackPort privateTracks,
                                     VehicleHistoryPort history, Clock clock) {
        this.shareLinks = shareLinks;
        this.liveStatePort = liveStatePort;
        this.privateTracks = privateTracks;
        this.history = history;
        this.clock = clock;
    }

    public PublicTrack execute(String token) {
        Instant now = Instant.now(clock);
        ShareLink link = resolve(token, now);
        boolean visible = "VEHICLE".equals(link.kind()) || "ACTIVE".equals(link.tripStatus());
        return new PublicTrack(link, visible ? liveStatePort.findLiveState(link.vehicleId(), now)
                .filter(live -> link.shows(live.recordedAt())).orElse(null) : null,
                link.personal() == null ? null : privateTracks.find(link.vehicleId()));
    }

    /**
     * The planned path of the trip of the customer: also before it starts and after it arrives, without the vehicle (FTW-341).
     * A private link has the one of the trip of now, or of the {@code next} one.
     */
    public String route(String token, boolean next) {
        ShareLink link = resolve(token, clock.instant());
        String route = link.personal() != null
                ? privateTracks.route(link.vehicleId(), next ? RouteStatus.PLANNED : RouteStatus.ACTIVE).orElse(null)
                : next ? null : link.route();
        if (route == null) {
            throw new LinkNotFoundException();
        }
        return route;
    }

    /** The way of the vehicle since the private link was created, at most of the last 24 hours. */
    public LineString way(String token) {
        Instant now = clock.instant();
        ShareLink link = resolve(token, now);
        PrivateLink personal = link.personal();
        if (personal == null) {
            throw new LinkNotFoundException();
        }
        Instant oldest = now.minus(LONGEST_WAY);
        Instant from = personal.createdAt().isAfter(oldest) ? personal.createdAt() : oldest;
        List<List<Double>> points = new ArrayList<>();
        history.stream(personal.accountId(), link.vehicleId(), from, now, now, point -> {
            double lat = point.lat().doubleValue();
            double lon = point.lon().doubleValue();
            if (points.isEmpty() || GeoDistance.metres(points.getLast().get(1), points.getLast().get(0), lat, lon) >= STEP_METRES) {
                points.add(List.of(lon, lat));
            }
        });
        return new LineString(points);
    }

    private ShareLink resolve(String token, Instant now) {
        ShareLink link = shareLinks.findByToken(token).orElseThrow(LinkNotFoundException::new);
        ShareLink.Unavailable reason = link.unavailableAt(now);
        if (reason != null) {
            throw new LinkGoneException(reason);
        }
        return link;
    }

    /**
     * {@code live} is {@code null} when the device did not report yet, or not since the route of the customer started.
     * {@code details} is only for a private link.
     */
    public record PublicTrack(ShareLink link, @Nullable LiveState live, @Nullable PrivateTrack details) {
    }

    public static class LinkNotFoundException extends RuntimeException {
        public LinkNotFoundException() {
            super("Tracking link not found");
        }
    }

    public static class LinkGoneException extends RuntimeException {
        private final ShareLink.Unavailable reason;

        public LinkGoneException(ShareLink.Unavailable reason) {
            super("Tracking link is no longer available: " + reason);
            this.reason = reason;
        }

        public ShareLink.Unavailable reason() {
            return reason;
        }
    }
}
