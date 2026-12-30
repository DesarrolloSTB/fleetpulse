package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.*;

import com.fleetpulse.coreapi.application.port.out.CustomerPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.SavedRoutePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.trip.Customer;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.PlannedRoute;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripLine;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/** Plans, changes and shows the trips of a Fleet or Business account (FTW-199, FTW-242). */
public record ManageTripsUseCase(TripPort trips, SavedRoutePort savedRoutes, CustomerPort customers, TripAccess access,
                                 UserProfilePort profiles, LiveStatePort positions, VehicleCatalogPort vehicles,
                                 Clock clock) {
    public Trip plan(String subject, UUID vehicle, List<PlannedRoute> routes) {
        UserProfile user = access.requirePlannerWrite(subject);
        // A driver adds only to the vehicle that they drive now (FTW-334).
        if (isDriver(user) && vehicles.findVisibleById(subject, vehicle).isEmpty()) throw new TripRejected(VEHICLE_NOT_FOUND);
        return trips.plan(user.accountId(), vehicle, routes.stream().map(planned -> copy(user, planned)).toList());
    }
    /** The driver changes the list of their vehicle too, when the admin allows it (FTW-343). */
    public Trip changeRoutes(String subject, UUID id, List<PlannedRoute> routes) {
        UserProfile user = access.requirePlannerWrite(subject);
        return change(subject, id, trip -> trip.withPending(routes.stream()
                .map(planned -> planned.tripRouteId() == null ? copy(user, planned) : waiting(trip, planned.tripRouteId()))
                .toList(), now()));
    }
    /** The admin corrects one route of the trip. Without a saved route its path stays (FTW-361). */
    public Trip correctRoute(String subject, UUID id, UUID routeId, PlannedRoute right) {
        UUID account = access.requireAdminWrite(subject).accountId();
        var customer = customer(account, right.customerId());
        var path = right.savedRouteId() == null ? null : route(account, right.savedRouteId());
        return change(subject, id, trip -> trip.correct(routeId, path, right.reverse(), customer));
    }

    public Trip start(String subject, UUID id) {
        requireOperator(subject);
        return change(subject, id, trip -> trip.start(now()));
    }
    public Trip arrive(String subject, UUID id, @Nullable UUID seenRoute) {
        requireOperator(subject);
        Place position = positions.findLiveState(trips.get(subject, id).vehicleId(), clock.instant())
                .map(state -> new Place(null, state.lat(), state.lon())).orElse(null);
        return change(subject, id, trip -> isOn(trip, seenRoute) ? trip.arrive(position, now()) : trip);
    }
    public Trip cancelRoute(String subject, UUID id, @Nullable UUID seenRoute) {
        access.requirePlannerWrite(subject);
        return change(subject, id, trip -> trip.cancelRoute(seenRoute, now()));
    }
    public Trip end(String subject, UUID id) {
        access.requireAdminWrite(subject);
        return change(subject, id, trip -> trip.end(now()));
    }
    public Trip get(String subject, UUID id) {
        profile(subject);
        return trips.get(subject, id);
    }
    public List<Trip> list(String subject, @Nullable String status) {
        profile(subject);
        return trips.list(subject, status);
    }
    public List<TripLine> lines(String subject, List<UUID> routes, int points) {
        profile(subject);
        return trips.lines(subject, routes, points);
    }
    public List<TripLink> links(String subject, UUID id) {
        UserProfile user = profile(subject);
        var links = trips.links(subject, id);
        if (!"ACCOUNT_ADMIN".equals(user.role()) && !user.permissions().shareCustomer()) throw new TripRejected(SHARE_LINKS_NOT_ALLOWED);
        return links;
    }
    /** Sends the link of a route that waits or is on its way to the email of its customer (FTW-347). */
    public void emailLink(String subject, UUID id, UUID routeId) {
        if (!profile(subject).accountStatus().allowsWrites()) throw new TripRejected(ACCOUNT_READ_ONLY);
        var links = links(subject, id);
        TripRoute route = trips.get(subject, id).routes().stream().filter(r -> r.id().equals(routeId)).findFirst()
                .orElseThrow(() -> new TripRejected(ROUTE_NOT_FOUND));
        if (route.status() != RouteStatus.PLANNED && route.status() != RouteStatus.ACTIVE) throw new TripRejected(INVALID_TRIP_STATUS);
        if (links.stream().noneMatch(link -> link.customerId().equals(route.customerId()) && link.customerHasEmail())) {
            throw new TripRejected(CUSTOMER_WITHOUT_EMAIL);
        }
        if (!trips.emailLink(routeId)) throw new TripRejected(EMAIL_JUST_SENT);
    }
    /** The user must see the trip. A change that is not allowed returns the same trip. */
    private Trip change(String subject, UUID id, UnaryOperator<Trip> change) {
        trips.get(subject, id);
        return trips.change(id, trip -> {
            Trip changed = change.apply(trip);
            if (changed == trip) throw new TripRejected(INVALID_TRIP_STATUS);
            return changed;
        });
    }
    /** The vehicle can begin its next route while the person reads the question about this one (FTW-254). */
    private static boolean isOn(Trip trip, @Nullable UUID seenRoute) {
        return seenRoute == null || trip.first(RouteStatus.ACTIVE).filter(route -> seenRoute.equals(route.id())).isPresent();
    }
    /** A driver does not see the customers, and the trip keeps who added it (FTW-334). */
    private TripRoute copy(UserProfile user, PlannedRoute planned) {
        if (isDriver(user) && planned.customerId() != null) throw new TripRejected(ROLE_NOT_ALLOWED);
        UUID account = user.accountId();
        if (planned.savedRouteId() == null) throw new TripRejected(ROUTE_NOT_FOUND);
        TripRoute route = TripRoute.plan(route(account, planned.savedRouteId()), customer(account, planned.customerId()), planned.reverse());
        return isDriver(user) ? route.addedBy(user.name()) : route;
    }

    private SavedRoute route(UUID account, UUID id) {
        return savedRoutes.findById(account, id).orElseThrow(() -> new TripRejected(ROUTE_NOT_FOUND));
    }

    private @Nullable Customer customer(UUID account, @Nullable UUID id) {
        return id == null ? null : customers.findById(account, id).orElseThrow(() -> new TripRejected(CUSTOMER_NOT_FOUND));
    }
    /** It can start while the admin changes the order: then it does not wait any more, and it must not be added again. */
    private static TripRoute waiting(Trip trip, UUID id) {
        return trip.routes().stream().filter(route -> route.id().equals(id) && route.status() == RouteStatus.PLANNED)
                .findFirst().orElseThrow(() -> new TripRejected(INVALID_TRIP_STATUS));
    }
    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
    private UserProfile profile(String subject) {
        var user = profiles.findBySubject(subject).orElseThrow(() -> new TripRejected(NO_ACCOUNT));
        if (!user.plan().allowsUserManagement()) throw new TripRejected(PLAN_NOT_ALLOWED);
        return user;
    }
    private static boolean isDriver(UserProfile user) {
        return "DRIVER".equals(user.role());
    }
    private void requireOperator(String subject) {
        UserProfile user = profile(subject);
        if (!user.accountStatus().allowsWrites()) throw new TripRejected(ACCOUNT_READ_ONLY);
        if (!isDriver(user) && !"ACCOUNT_ADMIN".equals(user.role())) throw new TripRejected(ROLE_NOT_ALLOWED);
    }
}
