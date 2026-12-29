package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.RouteCalculatorPort;
import com.fleetpulse.coreapi.application.port.out.SavedRoutePort;
import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import com.fleetpulse.coreapi.domain.trip.RouteUse;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Calculates and manages the saved routes of the admin's account. */
public class ManageRoutesUseCase {
    private final TripAccess access;
    private final SavedRoutePort routes;
    private final RouteCalculatorPort calculator;

    public ManageRoutesUseCase(TripAccess access, SavedRoutePort routes, RouteCalculatorPort calculator) {
        this.access = access;
        this.routes = routes;
        this.calculator = calculator;
    }

    /** Only the admin sees the routes that were for one trip and nobody saved (FTW-360). */
    public List<RouteUse> list(String subject, boolean listed) {
        UserProfile profile = listed ? access.requirePlanner(subject) : access.requireAdmin(subject);
        return routes.findByAccount(profile.accountId(), listed);
    }

    /** A route that is not listed is only for one trip (FTW-331), like each route that a driver draws (FTW-334). */
    public SavedRoute create(String subject, String name, @Nullable Place origin, @Nullable Place destination,
                             @Nullable CalculationType requested, boolean listed) {
        UserProfile profile = access.requirePlannerWrite(subject);
        validate(origin, destination, requested);
        RouteCalculation calculated = calculator.calculate(origin, destination, requested);
        return routes.create(profile.accountId(), name, origin, destination, calculated.geometry(),
                calculated.calculationType(), listed && "ACCOUNT_ADMIN".equals(profile.role()));
    }

    public SavedRoute update(String subject, UUID routeId, String name, @Nullable Place origin,
                             @Nullable Place destination, @Nullable CalculationType requested) {
        UserProfile profile = access.requireAdminWrite(subject);
        validate(origin, destination, requested);
        routes.findById(profile.accountId(), routeId)
                .orElseThrow(() -> new TripRejected(TripRejected.Reason.ROUTE_NOT_FOUND));
        RouteCalculation calculated = calculator.calculate(origin, destination, requested);
        return routes.update(profile.accountId(), routeId, name, origin, destination,
                        calculated.geometry(), calculated.calculationType())
                .orElseThrow(() -> new TripRejected(TripRejected.Reason.ROUTE_NOT_FOUND));
    }

    public void keep(String subject, UUID routeId, String name) {
        if (!routes.keep(access.requireAdminWrite(subject).accountId(), routeId, name)) {
            throw new TripRejected(TripRejected.Reason.ROUTE_NOT_FOUND);
        }
    }

    public void delete(String subject, UUID routeId) {
        UserProfile profile = access.requireAdminWrite(subject);
        if (routes.isPending(profile.accountId(), routeId)) {
            throw new TripRejected(TripRejected.Reason.ROUTE_IN_USE);
        }
        if (!routes.delete(profile.accountId(), routeId)) {
            throw new TripRejected(TripRejected.Reason.ROUTE_NOT_FOUND);
        }
    }

    public RouteCalculation calculate(String subject, @Nullable Place origin,
                                      @Nullable Place destination, @Nullable CalculationType requested) {
        access.requirePlanner(subject);
        validate(origin, destination, requested);
        return calculator.calculate(origin, destination, requested);
    }

    private static void validate(@Nullable Place origin, @Nullable Place destination,
                                 @Nullable CalculationType requested) {
        if (requested == null) {
            throw new TripRejected(TripRejected.Reason.INVALID_ROUTE);
        }
        if (!valid(origin) || !valid(destination)) {
            throw new TripRejected(TripRejected.Reason.INVALID_PLACE);
        }
    }

    private static boolean valid(@Nullable Place place) {
        return place != null && place.lat() >= -90 && place.lat() <= 90
                && place.lon() >= -180 && place.lon() <= 180;
    }
}
