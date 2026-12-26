package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.RouteWayPort;
import com.fleetpulse.coreapi.domain.trip.RouteWay;
import java.util.List;
import java.util.UUID;

/** The admin keeps the other road of a trip with a name, or says that it was only that time (FTW-335). */
public record ManageRouteWaysUseCase(TripAccess access, RouteWayPort ways) {

    public List<RouteWay> list(String subject) {
        return ways.findByAccount(access.requireAdmin(subject).accountId());
    }

    public void save(String subject, UUID wayId, String name) {
        check(ways.save(access.requireAdminWrite(subject).accountId(), wayId, name.trim()));
    }

    public void delete(String subject, UUID wayId) {
        check(ways.delete(access.requireAdminWrite(subject).accountId(), wayId));
    }

    private static void check(boolean found) {
        if (!found) throw new TripRejected(TripRejected.Reason.ROUTE_NOT_FOUND);
    }
}
