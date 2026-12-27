package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Clock;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Opens a customer tracking link (FTW-73): only a known, unrevoked, unexpired link shows the vehicle. */
public class ResolvePublicTrackUseCase {
    private final ShareLinkPort shareLinks;
    private final LiveStatePort liveStatePort;
    private final Clock clock;

    public ResolvePublicTrackUseCase(ShareLinkPort shareLinks, LiveStatePort liveStatePort, Clock clock) {
        this.shareLinks = shareLinks;
        this.liveStatePort = liveStatePort;
        this.clock = clock;
    }

    public PublicTrack execute(String token) {
        Instant now = Instant.now(clock);
        ShareLink link = resolve(token, now);
        boolean visible = "VEHICLE".equals(link.kind()) || "ACTIVE".equals(link.tripStatus());
        return new PublicTrack(link, visible ? liveStatePort.findLiveState(link.vehicleId(), now)
                .filter(live -> link.shows(live.recordedAt())).orElse(null) : null);
    }

    /** The planned path of the trip of the customer: also before it starts and after it arrives, without the vehicle (FTW-341). */
    public String route(String token) {
        String route = resolve(token, clock.instant()).route();
        if (route == null) {
            throw new LinkNotFoundException();
        }
        return route;
    }

    private ShareLink resolve(String token, Instant now) {
        ShareLink link = shareLinks.findByToken(token).orElseThrow(LinkNotFoundException::new);
        ShareLink.Unavailable reason = link.unavailableAt(now);
        if (reason != null) {
            throw new LinkGoneException(reason);
        }
        return link;
    }

    /** {@code live} is {@code null} when the device did not report yet, or not since the route of the customer started. */
    public record PublicTrack(ShareLink link, @Nullable LiveState live) {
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
