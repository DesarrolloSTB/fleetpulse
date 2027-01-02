package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.TripsApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ShareLink;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Trip;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripLine;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripRoute;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripRouteCorrection;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripRouteInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripRoutesInput;
import com.fleetpulse.coreapi.application.usecase.ListHistoryUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageTripsUseCase;
import com.fleetpulse.coreapi.domain.trip.PlannedRoute;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TripsController implements TripsApi {
    private static final String READ = "hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')";
    private static final String OPERATE = "hasAnyRole('ACCOUNT_ADMIN', 'DRIVER')";
    private final ManageTripsUseCase trips;
    private final ListHistoryUseCase history;

    TripsController(ManageTripsUseCase trips, ListHistoryUseCase history) {
        this.trips = trips;
        this.history = history;
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<List<Trip>> listTrips(@Nullable String status, @Nullable LocalDate from,
                                                @Nullable LocalDate to) {
        var found = from == null && to == null ? trips.list(CurrentUser.subject(), status)
                : history.trips(CurrentUser.subject(), status, from, to);
        return ResponseEntity.ok(found.stream().map(TripsController::map).toList());
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<Trip> getTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.get(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> planTrip(TripInput input) {
        var trip = trips.plan(CurrentUser.subject(), input.getVehicleId(), toRoutes(input.getRoutes()));
        return ResponseEntity.status(HttpStatus.CREATED).body(map(trip));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> changeTripRoutes(UUID tripId, TripRoutesInput input) {
        return ResponseEntity.ok(map(trips.changeRoutes(CurrentUser.subject(), tripId, toRoutes(input.getRoutes()))));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Trip> correctTripRoute(UUID tripId, UUID tripRouteId, TripRouteCorrection input) {
        var right = new PlannedRoute(null, input.getRouteId(), input.getCustomerId(), input.getReverse());
        return ResponseEntity.ok(map(trips.correctRoute(CurrentUser.subject(), tripId, tripRouteId, right)));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> cancelTripRoute(UUID tripId, @Nullable UUID tripRouteId) {
        return ResponseEntity.ok(map(trips.cancelRoute(CurrentUser.subject(), tripId, tripRouteId)));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> startTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.start(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> arriveTrip(UUID tripId, @Nullable UUID tripRouteId) {
        return ResponseEntity.ok(map(trips.arrive(CurrentUser.subject(), tripId, tripRouteId)));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Trip> endTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.end(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<List<ShareLink>> listTripShareLinks(UUID tripId) {
        return ResponseEntity.ok(trips.links(CurrentUser.subject(), tripId).stream()
                .map(link -> new ShareLink().kind(ShareLink.KindEnum.TRIP).id(link.id()).token(link.token())
                        .expiresAt(link.expiresAt()).revoked(link.revoked())
                        .customerId(link.customerId()).customerName(link.customerName())
                        .customerHasEmail(link.customerHasEmail())
                        .url(URI.create("/track/" + link.token()))).toList());
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<Void> emailTripShareLink(UUID tripId, UUID tripRouteId) {
        trips.emailLink(CurrentUser.subject(), tripId, tripRouteId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<List<TripLine>> listTripLines(List<UUID> tripRouteId, Integer points) {
        return ResponseEntity.ok(trips.lines(CurrentUser.subject(), tripRouteId, points).stream()
                .map(line -> new TripLine().tripRouteId(line.tripRouteId()).geometry(RouteMapper.toLineString(line.geometry())))
                .toList());
    }

    private static List<PlannedRoute> toRoutes(List<TripRouteInput> routes) {
        return routes.stream()
                .map(route -> new PlannedRoute(route.getTripRouteId(), route.getRouteId(), route.getCustomerId(), route.getReverse())).toList();
    }

    private static Trip map(com.fleetpulse.coreapi.domain.trip.Trip trip) {
        return new Trip().id(trip.id()).vehicleId(trip.vehicleId()).vehiclePlate(trip.vehiclePlate())
                .status(Trip.StatusEnum.fromValue(trip.status().name())).createdAt(trip.createdAt())
                .startedAt(trip.startedAt()).arrivedAt(trip.arrivedAt()).endedAt(trip.endedAt())
                .routes(trip.routes().stream().map(TripsController::map).toList());
    }

    private static TripRoute map(com.fleetpulse.coreapi.domain.trip.TripRoute route) {
        return new TripRoute().id(route.id()).routeId(route.savedRouteId()).reversed(route.reversed())
                .customerId(route.customerId()).customerName(route.customerName())
                .origin(RouteMapper.toPlaceModel(route.origin())).destination(RouteMapper.toPlaceModel(route.destination()))
                .status(TripRoute.StatusEnum.fromValue(route.status().name())).startedAt(route.progress().startedAt())
                .arrivedAt(route.progress().arrivedAt()).expectedArrival(route.facts().expectedArrival())
                .arrivedFar(route.progress().arrivedFar())
                .driverName(route.facts().driverName()).addedBy(route.facts().addedBy())
                .distanceKm(decimal(route.facts().distanceKm()))
                .movingMinutes(decimal(route.facts().movingMinutes())).stoppedMinutes(decimal(route.stoppedMinutes()));
    }

    private static @Nullable BigDecimal decimal(@Nullable Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }
}
