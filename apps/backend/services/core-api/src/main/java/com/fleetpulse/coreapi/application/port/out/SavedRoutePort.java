package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Saved routes of an account; every operation is filtered by the account id. */
public interface SavedRoutePort {
    /** Without the ones that are only for one trip. */
    List<SavedRoute> findByAccount(UUID accountId);

    Optional<SavedRoute> findById(UUID accountId, UUID routeId);

    SavedRoute create(UUID accountId, String name, Place origin, Place destination,
                      LineString geometry, CalculationType calculationType, boolean listed);

    Optional<SavedRoute> update(UUID accountId, UUID routeId, String name, Place origin,
                                Place destination, LineString geometry, CalculationType calculationType);

    /** True when a trip still has to drive it. */
    boolean isPending(UUID accountId, UUID routeId);

    boolean delete(UUID accountId, UUID routeId);
}
