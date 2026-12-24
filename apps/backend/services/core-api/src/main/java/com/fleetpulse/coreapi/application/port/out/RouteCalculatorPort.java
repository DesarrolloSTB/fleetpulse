package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;

/** Calculates a route and falls back to a straight line when routing services fail. */
public interface RouteCalculatorPort {
    RouteCalculation calculate(Place origin, Place destination, CalculationType requested);
}
