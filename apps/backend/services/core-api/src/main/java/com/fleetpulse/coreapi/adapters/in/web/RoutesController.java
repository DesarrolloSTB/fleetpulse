package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.RoutesApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.NewRouteInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.RouteCalculation;
import com.fleetpulse.coreapi.adapters.in.web.api.model.RouteRequest;
import com.fleetpulse.coreapi.adapters.in.web.api.model.RouteWay;
import com.fleetpulse.coreapi.adapters.in.web.api.model.RouteWayInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SavedRoute;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SavedRouteInput;
import com.fleetpulse.coreapi.application.usecase.ManageRouteWaysUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageRoutesUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RoutesController implements RoutesApi {
    private static final String PLANNERS = "hasAnyRole('ACCOUNT_ADMIN', 'DRIVER')";

    private final ManageRoutesUseCase routes;
    private final ManageRouteWaysUseCase ways;

    RoutesController(ManageRoutesUseCase routes, ManageRouteWaysUseCase ways) {
        this.routes = routes;
        this.ways = ways;
    }

    @Override
    @PreAuthorize(PLANNERS)
    public ResponseEntity<List<SavedRoute>> listRoutes(Boolean listed) {
        return ResponseEntity.ok(routes.list(CurrentUser.subject(), listed).stream()
                .map(RouteMapper::toSavedRoute)
                .toList());
    }

    @Override
    @PreAuthorize(PLANNERS)
    public ResponseEntity<SavedRoute> createRoute(NewRouteInput input) {
        var created = routes.create(CurrentUser.subject(), input.getName(),
                RouteMapper.toPlace(input.getOrigin()), RouteMapper.toPlace(input.getDestination()),
                RouteMapper.toType(input.getCalculationType()), input.getListed());
        return ResponseEntity.status(HttpStatus.CREATED).body(RouteMapper.toSavedRoute(created));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<SavedRoute> updateRoute(UUID routeId, SavedRouteInput input) {
        var updated = routes.update(CurrentUser.subject(), routeId, input.getName(),
                RouteMapper.toPlace(input.getOrigin()), RouteMapper.toPlace(input.getDestination()),
                RouteMapper.toType(input.getCalculationType()));
        return ResponseEntity.ok(RouteMapper.toSavedRoute(updated));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> keepRoute(UUID routeId, RouteWayInput input) {
        routes.keep(CurrentUser.subject(), routeId, input.getName());
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> deleteRoute(UUID routeId) {
        routes.delete(CurrentUser.subject(), routeId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize(PLANNERS)
    public ResponseEntity<RouteCalculation> calculateRoute(RouteRequest request) {
        var calculated = routes.calculate(CurrentUser.subject(),
                RouteMapper.toPlace(request.getOrigin()), RouteMapper.toPlace(request.getDestination()),
                RouteMapper.toType(request.getCalculationType()));
        return ResponseEntity.ok(RouteMapper.toRouteCalculation(calculated));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<List<RouteWay>> listRouteWays() {
        return ResponseEntity.ok(ways.list(CurrentUser.subject()).stream().map(RouteMapper::toRouteWay).toList());
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> saveRouteWay(UUID wayId, RouteWayInput input) {
        ways.save(CurrentUser.subject(), wayId, input.getName());
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> deleteRouteWay(UUID wayId) {
        ways.delete(CurrentUser.subject(), wayId);
        return ResponseEntity.noContent().build();
    }
}
