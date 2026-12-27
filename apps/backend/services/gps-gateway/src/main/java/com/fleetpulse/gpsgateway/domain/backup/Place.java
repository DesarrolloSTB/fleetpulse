package com.fleetpulse.gpsgateway.domain.backup;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;

/** A point of the map, and when something was there. */
public record Place(Instant at, double lat, double lon) {

    static Place of(Position position) {
        return new Place(position.recordedAt(), position.lat(), position.lon());
    }

    boolean within(int metres, Place other) {
        return Position.metresBetween(lat, lon, other.lat, other.lon) <= metres;
    }
}
