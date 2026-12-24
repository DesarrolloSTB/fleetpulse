package com.fleetpulse.coreapi.adapters.in.graphql;

import com.fleetpulse.coreapi.adapters.in.web.CurrentUser;
import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase;
import com.fleetpulse.coreapi.application.usecase.ListAlertsUseCase;
import com.fleetpulse.coreapi.application.usecase.ListVisibleVehiclesUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageTripsUseCase;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripStatus;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

/**
 * FTW-44: the read-only GraphQL endpoint of the fleet dashboard (POST /api/v1/graphql).
 * Every query calls the same use cases the REST controllers use; there is no SQL and
 * no business rule here. The schema is the contract:
 * src/main/resources/graphql/schema.graphqls.
 */
@Controller
public class FleetGraphqlController {

    private static final String READ_ALL = "hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')";
    private static final String READ_HISTORY = "hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER')";

    private final ListVisibleVehiclesUseCase listVisible;
    private final GetVehicleHistoryUseCase history;
    private final ListAlertsUseCase alerts;
    private final ManageTripsUseCase trips;

    public FleetGraphqlController(ListVisibleVehiclesUseCase listVisible, GetVehicleHistoryUseCase history,
            ListAlertsUseCase alerts, ManageTripsUseCase trips) {
        this.listVisible = listVisible;
        this.history = history;
        this.alerts = alerts;
        this.trips = trips;
    }

    @QueryMapping
    @PreAuthorize(READ_ALL)
    public List<VehicleView> vehicles(@Argument Boolean online) {
        String subject = CurrentUser.subject();
        Map<UUID, List<String>> alertsByVehicle = activeAlertTypes(subject);
        List<VehicleView> views = listVisible.execute(subject).stream()
                .map(vehicle -> toView(vehicle, alertsByVehicle))
                .toList();
        return online == null ? views : views.stream()
                .filter(view -> view.online() == online.booleanValue())
                .toList();
    }

    /** A vehicle the user cannot see answers null (REST answers 404 there). */
    @QueryMapping
    @PreAuthorize(READ_ALL)
    public @Nullable VehicleView vehicle(@Argument String id) {
        String subject = CurrentUser.subject();
        return listVisible.findById(subject, UUID.fromString(id))
                .map(vehicle -> toView(vehicle, activeAlertTypes(subject)))
                .orElse(null);
    }

    @QueryMapping
    @PreAuthorize(READ_HISTORY)
    public List<PositionView> routeHistory(@Argument String vehicleId, @Argument String from, @Argument String to) {
        Instant start = Instant.parse(from);
        Instant end = Instant.parse(to);
        return history.execute(CurrentUser.subject(), UUID.fromString(vehicleId), start, end).stream()
                .map(FleetGraphqlController::toPosition)
                .toList();
    }

    /** The same numbers as the web dashboard counters (FTW-44 spec, section 3). */
    @QueryMapping
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public FleetSummaryView fleetSummary() {
        String subject = CurrentUser.subject();
        List<VehicleWithLiveState> visible = listVisible.execute(subject);
        int online = (int) visible.stream()
                .filter(vehicle -> vehicle.live() != null && vehicle.live().status() == VehicleStatus.ONLINE)
                .count();
        int activeAlerts = alerts.list(subject, true).map(List::size).orElse(0);
        return new FleetSummaryView(visible.size(), online, onTripVehicles(subject), activeAlerts);
    }

    /** One call for every vehicle: the alerts field must not query the alerts per vehicle. */
    private Map<UUID, List<String>> activeAlertTypes(String subject) {
        return alerts.list(subject, true).stream()
                .flatMap(List::stream)
                .collect(Collectors.groupingBy(Alert::vehicleId,
                        Collectors.mapping(alert -> alert.type().name(), Collectors.toList())));
    }

    /** Vehicles with an ACTIVE trip. A Personal plan or a missing profile has no trips (FTW-199): zero, not an error. */
    private int onTripVehicles(String subject) {
        try {
            return (int) trips.list(subject, TripStatus.ACTIVE.name()).stream()
                    .map(Trip::vehicleId).distinct().count();
        } catch (TripRejected rejected) {
            return switch (rejected.reason()) {
                case NO_ACCOUNT, PLAN_NOT_ALLOWED -> 0;
                default -> throw rejected;
            };
        }
    }

    private static VehicleView toView(VehicleWithLiveState vehicle, Map<UUID, List<String>> alertsByVehicle) {
        LiveState live = vehicle.live();
        // online is VehicleStatus.ONLINE, the definition the dashboard counter uses (spec section 3).
        boolean online = live != null && live.status() == VehicleStatus.ONLINE;
        return new VehicleView(vehicle.vehicle().id().toString(), vehicle.vehicle().plate(), online,
                live == null ? null : toPosition(live),
                alertsByVehicle.getOrDefault(vehicle.vehicle().id(), List.of()));
    }

    private static PositionView toPosition(HistoryPoint point) {
        return new PositionView(point.recordedAt().toString(), point.lat().doubleValue(), point.lon().doubleValue(),
                point.speed() == null ? null : point.speed().doubleValue(), null, null);
    }

    private static PositionView toPosition(LiveState live) {
        return new PositionView(live.recordedAt().toString(), live.lat(), live.lon(), live.speed(),
                live.ignition(), live.battery());
    }

    /** GraphQL views: record components map to the schema fields by name. */
    public record VehicleView(String id, String plate, boolean online, @Nullable PositionView lastPosition,
            List<String> activeAlerts) {
    }

    public record PositionView(String time, double lat, double lng, @Nullable Double speed,
            @Nullable Boolean ignition, @Nullable Integer battery) {
    }

    public record FleetSummaryView(int vehicles, int online, int onTrip, int activeAlerts) {
    }
}