package com.fleetpulse.coreapi.adapters.out.routing;

import com.fleetpulse.coreapi.application.port.out.RouteCalculatorPort;
import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** TRUCK tries Valhalla, then OSRM, then a straight line; CAR skips Valhalla. */
@Component
public class FallbackRouteCalculator implements RouteCalculatorPort {
    private static final double STRAIGHT_LINE_KMH = 40.0;

    private final ValhallaClient valhalla;
    private final OsrmClient osrm;

    public FallbackRouteCalculator(
            @Value("${fleetpulse.routing.valhalla-url:https://valhalla1.openstreetmap.de}") String valhallaUrl,
            @Value("${fleetpulse.routing.osrm-url:https://router.project-osrm.org}") String osrmUrl) {
        this.valhalla = new ValhallaClient(valhallaUrl);
        this.osrm = new OsrmClient(osrmUrl);
    }

    @Override
    public RouteCalculation calculate(Place origin, Place destination, CalculationType requested) {
        if (requested == CalculationType.STRAIGHT_LINE) {
            return straightLine(origin, destination);
        }
        if (requested == CalculationType.TRUCK) {
            Optional<RouteCalculation> truck = valhalla.route(origin, destination);
            if (truck.isPresent()) {
                return truck.get();
            }
        }
        Optional<RouteCalculation> car = osrm.route(origin, destination);
        return car.orElseGet(() -> straightLine(origin, destination));
    }

    private static RouteCalculation straightLine(Place origin, Place destination) {
        double distanceKm = GeoDistance.metres(origin.lat(), origin.lon(),
                destination.lat(), destination.lon()) / 1000.0;
        double durationMin = distanceKm / STRAIGHT_LINE_KMH * 60.0;
        LineString geometry = new LineString(List.of(
                List.of(origin.lon(), origin.lat()),
                List.of(destination.lon(), destination.lat())));
        return new RouteCalculation(geometry, distanceKm, durationMin, CalculationType.STRAIGHT_LINE);
    }
}
