package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteUse;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Saved routes of an account; every operation is filtered by the account id. */
public interface SavedRoutePort {
    /** The saved ones, or the last ones that were only for one trip. First the ones of a trip that did not start, then the last used. */
    List<RouteUse> findByAccount(UUID accountId, boolean listed);

    Optional<SavedRoute> findById(UUID accountId, UUID routeId);

    SavedRoute create(UUID accountId, String name, Place origin, Place destination,
                      LineString geometry, CalculationType calculationType, boolean listed);

    Optional<SavedRoute> update(UUID accountId, UUID routeId, String name, Place origin,
                                Place destination, LineString geometry, CalculationType calculationType);

    /** Puts the route of one trip in the list, with its path. False when it does not exist. */
    boolean keep(UUID accountId, UUID routeId, String name);

    /** True when a trip still has to drive it. */
    boolean isPending(UUID accountId, UUID routeId);

    boolean delete(UUID accountId, UUID routeId);
}
