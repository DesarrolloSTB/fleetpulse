package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.model.PrivateTrack;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase.PublicTrack;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;

/** What only the page of a private link shows (FTW-346). */
final class PrivateTrackMapper {
    private PrivateTrackMapper() {
    }

    static @Nullable PrivateTrack toDetails(PublicTrack track) {
        var link = track.link().personal();
        var details = track.details();
        if (link == null || details == null) return null;
        return new PrivateTrack(link.untilArrival(), details.hasNextTrip())
                .driverName(details.driverName())
                .driverPhone(details.driverPhone())
                .tripStartedAt(utc(details.tripStartedAt()))
                .sosAt(utc(details.sosAt()));
    }

    private static @Nullable OffsetDateTime utc(@Nullable Instant time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC);
    }
}
