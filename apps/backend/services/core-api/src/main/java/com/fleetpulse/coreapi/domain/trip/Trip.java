package com.fleetpulse.coreapi.domain.trip;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The list of a vehicle: what it drives, in order (FTW-242). For the person who uses the app, each route of the list is a
 * trip (FTW-330). A change that is not allowed returns the same list.
 */
public record Trip(UUID id, UUID vehicleId, String vehiclePlate, TripStatus status, OffsetDateTime createdAt,
                   @Nullable OffsetDateTime startedAt, @Nullable OffsetDateTime arrivedAt,
                   @Nullable OffsetDateTime endedAt, List<TripRoute> routes) {
    private static final double NEAR_METRES = 200;
    private static final Duration STAY = Duration.ofMinutes(3);

    public Optional<TripRoute> first(RouteStatus wanted) {
        return routes.stream().filter(route -> route.status() == wanted).findFirst();
    }

    /** Starts the next route. The first one also starts the trip. */
    public Trip start(OffsetDateTime now) {
        if (first(RouteStatus.ACTIVE).isPresent()) return this;
        return first(RouteStatus.PLANNED).map(next -> new Trip(id, vehicleId, vehiclePlate, TripStatus.ACTIVE, createdAt,
                startedAt == null ? now : startedAt, null, null, change(next, next.progress().start(now)))).orElse(this);
    }

    /** When the next route begins here, the minutes at this destination count for it too. */
    public Trip arrive(@Nullable Place position, OffsetDateTime now) {
        return first(RouteStatus.ACTIVE).map(route -> {
            var since = route.progress().nearDestinationSince();
            boolean far = position == null || !near(position, route.destination());
            Trip arrived = with(change(route, route.progress().arrive(now, position, far)));
            return arrived.first(RouteStatus.PLANNED).filter(next -> position != null && near(position, next.origin()))
                    .map(next -> arrived.with(arrived.change(next, next.progress().nearOrigin(since == null ? now : since))))
                    .orElse(arrived).finishIfDone(now);
        }).orElse(this);
    }

    /** Cancels the current route, or the wanted one, which can still wait. The others stay. */
    public Trip cancelRoute(@Nullable UUID wanted, OffsetDateTime now) {
        var found = wanted == null ? first(RouteStatus.ACTIVE) : routes.stream().filter(route -> route.id().equals(wanted))
                .filter(route -> route.status() == RouteStatus.ACTIVE || route.status() == RouteStatus.PLANNED).findFirst();
        return found.map(route -> with(change(route, route.progress().cancel())).finishIfDone(now)).orElse(this);
    }

    /** New routes go to the end. */
    public Trip add(List<TripRoute> more) {
        return with(Stream.concat(routes.stream(), more.stream()).toList());
    }

    /** Only the routes that started in this time: a list can take many days. */
    public Trip startedBetween(Instant from, Instant to) {
        return with(routes.stream().filter(route -> isBetween(route.progress().startedAt(), from, to)).toList());
    }

    /** Replaces the routes that did not start. */
    public Trip withPending(List<TripRoute> pending, OffsetDateTime now) {
        boolean open = status == TripStatus.ACTIVE || status == TripStatus.PLANNED && !pending.isEmpty();
        if (!open) return this;
        var kept = routes.stream().filter(route -> route.status() != RouteStatus.PLANNED);
        return with(Stream.concat(kept, pending.stream()).toList()).finishIfDone(now);
    }

    /** Another path or customer for a route that was not canceled. The others and their order stay (FTW-361). */
    public Trip correct(UUID wanted, @Nullable SavedRoute path, boolean reversed, @Nullable Customer customer) {
        return routes.stream().filter(route -> route.id().equals(wanted) && route.status() != RouteStatus.CANCELED).findFirst()
                .map(route -> with(map(other -> other != route ? other : path == null ? route.of(customer)
                        : corrected(route, TripRoute.plan(path, customer, reversed))))).orElse(this);
    }

    public Trip end(OffsetDateTime now) {
        if (status == TripStatus.ENDED) return this;
        return new Trip(id, vehicleId, vehiclePlate, TripStatus.ENDED, createdAt, startedAt, arrivedAt, now,
                map(route -> route.status() == RouteStatus.ARRIVED ? route : route.with(route.progress().cancel())));
    }

    /** What a new position changes: the arrival of the current route, or the start of the next one. */
    public Trip observe(Place position, OffsetDateTime now) {
        if (status != TripStatus.ACTIVE) return this;
        var active = first(RouteStatus.ACTIVE);
        if (active.isPresent()) {
            var since = active.get().progress().nearDestinationSince();
            boolean near = near(position, active.get().destination());
            if (near && stayed(since, now)) return arrive(position, now);
            return near == (since != null) ? this
                    : with(change(active.get(), active.get().progress().nearDestination(near ? now : null)));
        }
        var next = first(RouteStatus.PLANNED).orElseThrow();
        var since = next.progress().nearOriginSince();
        boolean near = near(position, next.origin());
        if (!near && stayed(since, now)) return start(now);
        return near == (since != null) ? this : with(change(next, next.progress().nearOrigin(near ? now : null)));
    }

    private Trip finishIfDone(OffsetDateTime now) {
        if (first(RouteStatus.ACTIVE).or(() -> first(RouteStatus.PLANNED)).isPresent()) return this;
        boolean arrived = first(RouteStatus.ARRIVED).isPresent();
        return new Trip(id, vehicleId, vehiclePlate, arrived ? TripStatus.ARRIVED : TripStatus.ENDED, createdAt, startedAt,
                arrived ? now : null, arrived ? null : now, routes);
    }

    private Trip with(List<TripRoute> changed) {
        return new Trip(id, vehicleId, vehiclePlate, status, createdAt, startedAt, arrivedAt, endedAt, changed);
    }

    private List<TripRoute> change(TripRoute route, RouteProgress progress) {
        return map(other -> other == route ? route.with(progress) : other);
    }

    private List<TripRoute> map(UnaryOperator<TripRoute> change) {
        return routes.stream().map(change).toList();
    }

    /** The place where it arrived does not change, but now it can be the destination. */
    private static TripRoute corrected(TripRoute route, TripRoute right) {
        Place arrived = route.progress().arrivedPosition();
        boolean far = route.status() == RouteStatus.ARRIVED && (arrived == null || !near(arrived, right.destination()));
        return right.replaces(route, far);
    }

    private static boolean stayed(@Nullable OffsetDateTime since, OffsetDateTime now) {
        return since != null && !since.isAfter(now.minus(STAY));
    }

    private static boolean isBetween(@Nullable OffsetDateTime time, Instant from, Instant to) {
        return time != null && !time.toInstant().isBefore(from) && time.toInstant().isBefore(to);
    }

    private static boolean near(Place one, Place other) {
        return GeoDistance.metres(one.lat(), one.lon(), other.lat(), other.lon()) < NEAR_METRES;
    }
}
