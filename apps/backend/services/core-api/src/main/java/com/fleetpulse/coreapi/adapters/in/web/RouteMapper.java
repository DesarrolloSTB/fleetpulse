package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.model.CalculationType;
import com.fleetpulse.coreapi.adapters.in.web.api.model.LineString;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Place;
import com.fleetpulse.coreapi.adapters.in.web.api.model.RouteCalculation;
import com.fleetpulse.coreapi.adapters.in.web.api.model.RouteWay;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SavedRoute;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.RouteUse;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Maps route and place domain models to the generated contract models and back. */
final class RouteMapper {
    private RouteMapper() {
    }

    static com.fleetpulse.coreapi.domain.trip.Place toPlace(@Nullable Place input) {
        if (input == null || input.getLat() == null || input.getLon() == null) {
            throw new TripRejected(TripRejected.Reason.INVALID_PLACE);
        }
        return new com.fleetpulse.coreapi.domain.trip.Place(
                input.getName(), input.getLat().doubleValue(), input.getLon().doubleValue());
    }

    static com.fleetpulse.coreapi.domain.trip.CalculationType toType(@Nullable CalculationType type) {
        if (type == null) {
            throw new TripRejected(TripRejected.Reason.INVALID_ROUTE);
        }
        return com.fleetpulse.coreapi.domain.trip.CalculationType.valueOf(type.getValue());
    }

    static SavedRoute toSavedRoute(com.fleetpulse.coreapi.domain.trip.SavedRoute route) {
        return new SavedRoute()
                .id(route.id())
                .name(route.name())
                .origin(toPlaceModel(route.origin()))
                .destination(toPlaceModel(route.destination()))
                .calculationType(CalculationType.fromValue(route.calculationType().name()))
                .geometry(toLineString(route.geometry()));
    }

    static SavedRoute toSavedRoute(RouteUse use) {
        return toSavedRoute(use.route()).trips(use.trips()).lastUsedAt(use.lastUsedAt());
    }

    static RouteWay toRouteWay(com.fleetpulse.coreapi.domain.trip.RouteWay way) {
        return new RouteWay().id(way.id()).routeId(way.routeId()).tripRouteId(way.tripRouteId()).name(way.name())
                .geometry(toLineString(way.geometry())).distanceKm(BigDecimal.valueOf(way.distanceKm()));
    }

    static RouteCalculation toRouteCalculation(com.fleetpulse.coreapi.domain.trip.RouteCalculation route) {
        return new RouteCalculation()
                .geometry(toLineString(route.geometry()))
                .distanceKm(BigDecimal.valueOf(route.distanceKm()))
                .durationMin(BigDecimal.valueOf(route.durationMin()))
                .calculationType(CalculationType.fromValue(route.calculationType().name()));
    }

    static Place toPlaceModel(com.fleetpulse.coreapi.domain.trip.Place place) {
        return new Place().name(place.name()).lat(BigDecimal.valueOf(place.lat()))
                .lon(BigDecimal.valueOf(place.lon()));
    }

    static LineString toLineString(com.fleetpulse.coreapi.domain.trip.LineString line) {
        List<List<BigDecimal>> points = line.coordinates().stream()
                .map(pair -> pair.stream().map(BigDecimal::valueOf).toList())
                .toList();
        return new LineString().type(LineString.TypeEnum.LINE_STRING).coordinates(points);
    }
}
