package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.*;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Plans, starts, ends and shows the trips of a Fleet or Business account (FTW-199). */
public record ManageTripsUseCase(TripPort trips, TripAccess access, UserProfilePort profiles,
                                 LiveStatePort positions, Clock clock) {
    public Trip plan(String subject, UUID vehicle, UUID customer, UUID route) {
        UserProfile admin = access.requireAdminWrite(subject);
        return trips.plan(admin.accountId(), vehicle, customer, route, ManageVehicleShareLinksUseCase.randomToken(), subject);
    }

    public Trip start(String subject, UUID id) {
        requireOperator(subject);
        return trips.start(subject, id);
    }

    public Trip arrive(String subject, UUID id) {
        requireOperator(subject);
        Trip trip = trips.get(subject, id);
        var point = positions.findLiveState(trip.vehicleId(), clock.instant()).orElse(null);
        boolean far = point == null || GeoDistance.metres(point.lat(), point.lon(),
                trip.destinationLat(), trip.destinationLon()) > 200;
        return trips.arrive(subject, id, point, far);
    }

    public Trip end(String subject, UUID id) {
        access.requireAdminWrite(subject);
        return trips.end(subject, id);
    }

    public Trip get(String subject, UUID id) {
        profile(subject);
        return trips.get(subject, id);
    }

    public List<Trip> list(String subject, @Nullable String status) {
        profile(subject);
        return trips.list(subject, status);
    }

    public TripLink link(String subject, UUID id) {
        UserProfile user = profile(subject);
        var link = trips.link(subject, id);
        if (!"ACCOUNT_ADMIN".equals(user.role()) && !user.canShareLinks()) throw new TripRejected(SHARE_LINKS_NOT_ALLOWED);
        return link;
    }

    private UserProfile profile(String subject) {
        var user = profiles.findBySubject(subject).orElseThrow(() -> new TripRejected(NO_ACCOUNT));
        if (!user.plan().allowsUserManagement()) throw new TripRejected(PLAN_NOT_ALLOWED);
        return user;
    }

    private void requireOperator(String subject) {
        UserProfile user = profile(subject);
        requireWritable(user);
        if (!"DRIVER".equals(user.role()) && !"ACCOUNT_ADMIN".equals(user.role())) throw new TripRejected(ROLE_NOT_ALLOWED);
    }

    private static void requireWritable(UserProfile user) {
        if (!user.accountStatus().allowsWrites()) throw new TripRejected(ACCOUNT_READ_ONLY);
    }
}
