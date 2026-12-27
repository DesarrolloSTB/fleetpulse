package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.tracking.PrivateTrack;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import java.util.Optional;
import java.util.UUID;

/** What the person of a private link sees of a vehicle (FTW-346). */
public interface PrivateTrackPort {
    PrivateTrack find(UUID vehicleId);

    /** The planned path of the trip of now ({@code ACTIVE}) or of the next one ({@code PLANNED}). */
    Optional<String> route(UUID vehicleId, RouteStatus status);
}
