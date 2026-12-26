package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.RouteWay;
import java.util.List;
import java.util.UUID;

/** The other roads of the saved routes (FTW-335). */
public interface RouteWayPort {

    /** The planned road of a trip and the other ways of its route, also the ones that wait for an answer. */
    List<LineString> knownRoads(UUID tripRouteId);

    /** Keeps the road of a trip until the admin answers. The same trip is kept only once. */
    void found(FinishedRoute route, LineString geometry, double distanceKm);

    List<RouteWay> findByAccount(UUID accountId);

    boolean save(UUID accountId, UUID wayId, String name);

    boolean delete(UUID accountId, UUID wayId);
}
