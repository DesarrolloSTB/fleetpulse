package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Clock;
import java.time.Instant;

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
        ShareLink link = shareLinks.findByToken(token).orElseThrow(LinkNotFoundException::new);
        ShareLink.Unavailable reason = link.unavailableAt(now);
        if (reason != null) {
            throw new LinkGoneException(reason);
        }
        return new PublicTrack(link, liveStatePort.findLiveState(link.vehicleId(), now).orElse(null));
    }

    /** {@code live} is {@code null} when the device never reported. */
    public record PublicTrack(ShareLink link, LiveState live) {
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
