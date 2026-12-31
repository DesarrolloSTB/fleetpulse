package com.fleetpulse.coreapi.domain.trip;

import static com.fleetpulse.coreapi.domain.trip.RouteStatus.ACTIVE;
import static com.fleetpulse.coreapi.domain.trip.RouteStatus.ARRIVED;
import static com.fleetpulse.coreapi.domain.trip.RouteStatus.CANCELED;
import static com.fleetpulse.coreapi.domain.trip.RouteStatus.PLANNED;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The rules of FTW-242 without a database. */
class TripTest {
    private static final Place TULCAN = new Place("Tulcán", 0.81, -77.72);
    private static final Place QUITO = new Place("Quito", -0.18, -78.47);
    private static final Place QUITO_SOUTH = new Place("Quito south", -0.30, -78.55);
    private static final Place CUENCA = new Place("Cuenca", -2.90, -79.00);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-24T08:00:00-05:00");

    @Test
    void routesGoInOrderAndTheTripArrivesWithTheLastOne() {
        Trip first = trip(route(TULCAN, QUITO), route(QUITO_SOUTH, CUENCA)).start(NOW);
        assertThat(first.status()).isEqualTo(TripStatus.ACTIVE);
        assertThat(states(first)).containsExactly(ACTIVE, PLANNED);

        Trip between = first.arrive(QUITO, NOW.plusHours(5));
        assertThat(between.status()).isEqualTo(TripStatus.ACTIVE);
        assertThat(states(between)).containsExactly(ARRIVED, PLANNED);

        Trip last = between.start(NOW.plusHours(6));
        assertThat(last.startedAt()).isEqualTo(NOW);
        Trip done = last.arrive(CUENCA, NOW.plusHours(14));
        assertThat(done.status()).isEqualTo(TripStatus.ARRIVED);
        assertThat(done.arrivedAt()).isEqualTo(NOW.plusHours(14));
        assertThat(states(done)).containsExactly(ARRIVED, ARRIVED);
    }

    @Test
    void aChangeThatIsNotAllowedReturnsTheSameTrip() {
        Trip planned = trip(route(TULCAN, QUITO));
        assertThat(planned.arrive(QUITO, NOW)).isSameAs(planned);
        assertThat(planned.cancelRoute(null, NOW)).isSameAs(planned);
        assertThat(planned.withPending(List.of(), NOW)).isSameAs(planned);

        Trip active = planned.start(NOW);
        assertThat(active.start(NOW)).isSameAs(active);

        Trip done = active.arrive(QUITO, NOW);
        assertThat(done.start(NOW)).isSameAs(done);
        assertThat(done.withPending(List.of(route(QUITO, CUENCA)), NOW)).isSameAs(done);

        Trip ended = done.end(NOW);
        assertThat(ended.end(NOW)).isSameAs(ended);
    }

    @Test
    void arrivalKnowsIfTheVehicleWasFar() {
        Trip active = trip(route(TULCAN, QUITO)).start(NOW);
        assertThat(active.arrive(QUITO, NOW).routes().getFirst().progress().arrivedFar()).isFalse();
        assertThat(active.arrive(QUITO_SOUTH, NOW).routes().getFirst().progress().arrivedFar()).isTrue();
        assertThat(active.arrive(null, NOW).routes().getFirst().progress().arrivedFar()).isTrue();
    }

    @Test
    void theAdminCorrectsAPathWithoutStoppingTheTrip() {
        Trip active = trip(route(TULCAN, QUITO), route(QUITO, CUENCA)).start(NOW).observe(QUITO, NOW.plusHours(1));
        TripRoute wrong = active.routes().getFirst();
        Trip right = active.correct(wrong.id(), saved(CUENCA, QUITO_SOUTH), true, null);
        TripRoute corrected = right.routes().getFirst();
        assertThat(states(right)).containsExactly(ACTIVE, PLANNED);
        assertThat(corrected.id()).isEqualTo(wrong.id());
        assertThat(corrected.origin()).isEqualTo(QUITO_SOUTH);
        assertThat(corrected.destination()).isEqualTo(CUENCA);
        assertThat(corrected.progress().startedAt()).isEqualTo(NOW);
        assertThat(corrected.progress().nearDestinationSince()).isNull();
        assertThat(right.routes().getLast()).isEqualTo(active.routes().getLast());
    }

    @Test
    void anArrivalIsNotFarWhenTheDestinationIsCorrected() {
        Trip far = trip(route(TULCAN, QUITO)).start(NOW).arrive(QUITO_SOUTH, NOW.plusHours(5));
        UUID id = far.routes().getFirst().id();
        TripRoute right = far.correct(id, saved(TULCAN, QUITO_SOUTH), false, null).routes().getFirst();
        assertThat(right.progress().arrivedFar()).isFalse();
        assertThat(right.progress().arrivedAt()).isEqualTo(NOW.plusHours(5));
        assertThat(far.correct(id, saved(TULCAN, CUENCA), false, null).routes().getFirst().progress().arrivedFar()).isTrue();
    }

    @Test
    void onlyTheCustomerChangesWithoutAPath() {
        Trip far = trip(route(TULCAN, QUITO)).start(NOW).arrive(QUITO_SOUTH, NOW);
        TripRoute wrong = far.routes().getFirst();
        Customer customer = new Customer(UUID.randomUUID(), UUID.randomUUID(), "Client", null, null);
        TripRoute right = far.correct(wrong.id(), null, false, customer).routes().getFirst();
        assertThat(right.customerName()).isEqualTo("Client");
        assertThat(right.hasPathOf(wrong)).isTrue();
        assertThat(right.progress()).isEqualTo(wrong.progress());
    }

    @Test
    void aCanceledRouteIsNotCorrected() {
        Trip planned = trip(route(TULCAN, QUITO));
        UUID id = planned.routes().getFirst().id();
        Trip canceled = planned.cancelRoute(id, NOW);
        assertThat(canceled.correct(id, null, false, null)).isSameAs(canceled);
        assertThat(planned.correct(UUID.randomUUID(), null, false, null)).isSameAs(planned);
    }

    @Test
    void cancelingTheCurrentRouteKeepsTheTrip() {
        Trip between = trip(route(TULCAN, QUITO), route(QUITO, CUENCA)).start(NOW).cancelRoute(null, NOW);
        assertThat(between.status()).isEqualTo(TripStatus.ACTIVE);
        assertThat(states(between)).containsExactly(CANCELED, PLANNED);
        assertThat(states(between.start(NOW))).containsExactly(CANCELED, ACTIVE);
    }

    @Test
    void aTripWithoutMoreRoutesIsArrivedOrEnded() {
        Trip twoRoutes = trip(route(TULCAN, QUITO), route(QUITO, CUENCA)).start(NOW).arrive(QUITO, NOW);
        assertThat(twoRoutes.withPending(List.of(), NOW).status()).isEqualTo(TripStatus.ARRIVED);

        Trip nothingDriven = trip(route(TULCAN, QUITO)).start(NOW).cancelRoute(null, NOW);
        assertThat(nothingDriven.status()).isEqualTo(TripStatus.ENDED);
        assertThat(nothingDriven.endedAt()).isEqualTo(NOW);
        assertThat(nothingDriven.arrivedAt()).isNull();
    }

    @Test
    void endingATripCancelsWhatDidNotArrive() {
        Trip ended = trip(route(TULCAN, QUITO), route(QUITO, CUENCA), route(CUENCA, TULCAN))
                .start(NOW).arrive(QUITO, NOW).start(NOW).end(NOW);
        assertThat(ended.status()).isEqualTo(TripStatus.ENDED);
        assertThat(states(ended)).containsExactly(ARRIVED, CANCELED, CANCELED);
    }

    @Test
    void oneThatWaitsIsCanceledAndTheOthersStay() {
        TripRoute waiting = route(QUITO, CUENCA);
        Trip trip = trip(route(TULCAN, QUITO), waiting, route(CUENCA, TULCAN)).start(NOW);
        Trip changed = trip.cancelRoute(waiting.id(), NOW);
        assertThat(states(changed)).containsExactly(ACTIVE, CANCELED, PLANNED);
        assertThat(changed.cancelRoute(waiting.id(), NOW)).isSameAs(changed);

        TripRoute only = route(TULCAN, QUITO);
        assertThat(trip(only).cancelRoute(only.id(), NOW).status()).isEqualTo(TripStatus.ENDED);
    }

    @Test
    void aNewOneGoesToTheEndAndTheTripDoesNotFinishBeforeIt() {
        Trip trip = trip(route(TULCAN, QUITO)).start(NOW).add(List.of(route(QUITO, CUENCA)));
        assertThat(states(trip)).containsExactly(ACTIVE, PLANNED);
        assertThat(trip.arrive(QUITO, NOW).status()).isEqualTo(TripStatus.ACTIVE);
    }

    @Test
    void aDayHasOnlyWhatStartedOnIt() {
        Trip trip = trip(route(TULCAN, QUITO), route(QUITO, CUENCA), route(CUENCA, TULCAN)).start(NOW)
                .arrive(QUITO, NOW.plusHours(5)).start(NOW.plusDays(1));
        Trip second = trip.startedBetween(NOW.plusDays(1).toInstant(), NOW.plusDays(2).toInstant());
        assertThat(second.routes()).containsExactly(trip.routes().get(1));
    }

    @Test
    void thePendingRoutesChangeAndTheOthersStay() {
        TripRoute pending = route(QUITO, CUENCA);
        Trip trip = trip(route(TULCAN, QUITO), pending).start(NOW);
        TripRoute added = route(CUENCA, TULCAN);
        Trip changed = trip.withPending(List.of(added, pending), NOW);
        assertThat(changed.routes()).containsExactly(trip.routes().getFirst(), added, pending);
        assertThat(changed.status()).isEqualTo(TripStatus.ACTIVE);
    }

    @Test
    void arrivesAloneAfterThreeMinutesNearTheDestination() {
        Trip active = trip(route(TULCAN, QUITO)).start(NOW);
        assertThat(active.observe(TULCAN, NOW)).isSameAs(active);

        Trip near = active.observe(QUITO, NOW);
        assertThat(near.observe(QUITO, NOW.plusMinutes(2))).isSameAs(near);
        assertThat(near.observe(TULCAN, NOW.plusMinutes(2))).isEqualTo(active);
        assertThat(near.observe(QUITO, NOW.plusMinutes(3)).status()).isEqualTo(TripStatus.ARRIVED);
    }

    @Test
    void theNextRouteStartsWhenTheVehicleLeavesItsFirstPlace() {
        Trip between = trip(route(TULCAN, QUITO), route(QUITO_SOUTH, CUENCA)).start(NOW).arrive(QUITO, NOW);
        assertThat(between.observe(QUITO, NOW)).isSameAs(between);

        Trip waiting = between.observe(QUITO_SOUTH, NOW.plusMinutes(30));
        assertThat(waiting.observe(QUITO_SOUTH, NOW.plusMinutes(50))).isSameAs(waiting);
        // It only passed near the place.
        assertThat(waiting.observe(QUITO, NOW.plusMinutes(32))).isEqualTo(between);

        Trip left = waiting.observe(QUITO, NOW.plusMinutes(51));
        assertThat(states(left)).containsExactly(ARRIVED, ACTIVE);
        assertThat(left.routes().getLast().progress().startedAt()).isEqualTo(NOW.plusMinutes(51));
    }

    @Test
    void theMinutesOfTheArrivalCountWhenTheNextRouteBeginsThere() {
        Trip arrived = trip(route(TULCAN, QUITO), route(QUITO, CUENCA)).start(NOW)
                .observe(QUITO, NOW).observe(QUITO, NOW.plusMinutes(3));
        assertThat(states(arrived)).containsExactly(ARRIVED, PLANNED);
        assertThat(states(arrived.observe(QUITO_SOUTH, NOW.plusMinutes(4)))).containsExactly(ARRIVED, ACTIVE);
    }

    @Test
    void theFirstRouteWaitsForTheButton() {
        Trip planned = trip(route(TULCAN, QUITO));
        assertThat(planned.observe(TULCAN, NOW)).isSameAs(planned);
    }

    private static List<RouteStatus> states(Trip trip) {
        return trip.routes().stream().map(TripRoute::status).toList();
    }

    private static Trip trip(TripRoute... routes) {
        return new Trip(UUID.randomUUID(), UUID.randomUUID(), "PBA-1234", TripStatus.PLANNED, NOW, null, null, null,
                List.of(routes));
    }

    private static SavedRoute saved(Place origin, Place destination) {
        return new SavedRoute(UUID.randomUUID(), UUID.randomUUID(), "Right", origin, destination,
                new LineString(List.of()), CalculationType.TRUCK);
    }

    private static TripRoute route(Place origin, Place destination) {
        return new TripRoute(UUID.randomUUID(), UUID.randomUUID(), false, null, null, origin, destination,
                RouteProgress.PLANNED, RouteFacts.NONE);
    }
}
