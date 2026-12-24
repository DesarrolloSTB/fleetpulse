package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.TripsApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.LineString;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Place;
import com.fleetpulse.coreapi.adapters.in.web.api.model.ShareLink;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Trip;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TripInput;
import com.fleetpulse.coreapi.application.usecase.ManageTripsUseCase;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class TripsController implements TripsApi {
    private static final String READ = "hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')";
    private static final String OPERATE = "hasAnyRole('ACCOUNT_ADMIN', 'DRIVER')";
    private final ManageTripsUseCase trips;
    private final JsonMapper json;

    TripsController(ManageTripsUseCase trips, JsonMapper json) {
        this.trips = trips;
        this.json = json;
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<List<Trip>> listTrips(@Nullable String status) {
        return ResponseEntity.ok(trips.list(CurrentUser.subject(), status).stream().map(this::map).toList());
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<Trip> getTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.get(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Trip> planTrip(TripInput input) {
        var trip = trips.plan(CurrentUser.subject(), input.getVehicleId(), input.getCustomerId(), input.getRouteId());
        return ResponseEntity.status(HttpStatus.CREATED).body(map(trip));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> startTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.start(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize(OPERATE)
    public ResponseEntity<Trip> arriveTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.arrive(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Trip> endTrip(UUID tripId) {
        return ResponseEntity.ok(map(trips.end(CurrentUser.subject(), tripId)));
    }

    @Override
    @PreAuthorize(READ)
    public ResponseEntity<ShareLink> getTripShareLink(UUID tripId) {
        var link = trips.link(CurrentUser.subject(), tripId);
        return ResponseEntity.ok(new ShareLink().kind(ShareLink.KindEnum.TRIP).id(link.id()).token(link.token())
                .expiresAt(link.expiresAt()).revoked(link.revoked()).url(URI.create("/track/" + link.token())));
    }

    private Trip map(com.fleetpulse.coreapi.domain.trip.Trip trip) {
        return new Trip().id(trip.id()).vehicleId(trip.vehicleId()).vehiclePlate(trip.vehiclePlate())
                .customerId(trip.customerId()).customerName(trip.customerName())
                .origin(json.readValue(trip.origin(), Place.class)).destination(json.readValue(trip.destination(), Place.class))
                .plannedGeometry(json.readValue(trip.plannedGeometry(), LineString.class))
                .status(Trip.StatusEnum.fromValue(trip.status().name())).createdAt(trip.createdAt())
                .startedAt(trip.startedAt()).arrivedAt(trip.arrivedAt()).endedAt(trip.endedAt()).arrivedFar(trip.arrivedFar());
    }
}
