package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteCalculation;
import com.fleetpulse.coreapi.domain.trip.RouteWay;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/** The other ways of a saved route (FTW-335). */
class RouteWayPostgresTests extends TripPostgresFixture {

    private static final LineString COAST = new LineString(List.of(List.of(1.0, 1.0), List.of(0.5, 1.5), List.of(2.0, 2.0)));
    private JdbcRouteWayAdapter ways;
    private FinishedRoute finished;

    @BeforeEach
    void arrive() {
        ways = new JdbcRouteWayAdapter(jdbc);
        UUID trip = plan(leg()).id();
        trips.change(trip, t -> t.start(now.minusHours(1)));
        trips.change(trip, t -> t.arrive(route.destination(), now));
        finished = trips.toMeasure(now).getFirst();
    }

    @Test
    void aFoundWayWaitsUntilTheAdminNamesIt() {
        assertThat(finished.routeId()).isEqualTo(route.id());
        ways.found(finished, COAST, 567);
        ways.found(finished, COAST, 567);
        RouteWay way = ways.findByAccount(f.accountA).getFirst();
        assertThat(ways.findByAccount(f.accountA)).containsExactly(
                new RouteWay(way.id(), route.id(), finished.id(), null, COAST, 567));
        assertThat(ways.knownRoads(finished.id())).containsExactlyInAnyOrder(route.geometry(), COAST);
        assertThat(ways.save(f.accountA, way.id(), "By the coast")).isTrue();
        assertThat(ways.findByAccount(f.accountA)).extracting(RouteWay::name).containsExactly("By the coast");
    }

    @Test
    void aQuestionThatNobodyAnsweredCanComeBack() {
        ways.found(finished, COAST, 567);
        jdbc.sql("UPDATE trip_route SET arrived_at = arrived_at - INTERVAL '8 days'").update();
        assertThat(ways.knownRoads(finished.id())).containsExactly(route.geometry());
        ways.save(f.accountA, ways.findByAccount(f.accountA).getFirst().id(), "By the coast");
        assertThat(ways.knownRoads(finished.id())).hasSize(2);
    }

    @Test
    void aRouteForOnlyOneTripHasNoWays() {
        jdbc.sql("UPDATE saved_route SET listed = FALSE").update();
        assertThat(trips.toMeasure(now)).extracting(FinishedRoute::routeId).containsOnlyNulls();
    }

    @Test
    void anotherAccountCannotSeeOrChangeIt() {
        ways.found(finished, COAST, 567);
        UUID way = ways.findByAccount(f.accountA).getFirst().id();
        assertThat(ways.findByAccount(f.accountB)).isEmpty();
        assertThat(ways.save(f.accountB, way, "Mine")).isFalse();
        assertThat(ways.delete(f.accountB, way)).isFalse();
        assertThat(ways.delete(f.accountA, way)).isTrue();
        assertThat(ways.findByAccount(f.accountA)).isEmpty();
    }

    @Test
    void theAlertKnowsOnlyTheWaysWithAName() {
        trips.change(plan(leg()).id(), t -> t.start(now));
        jdbc.sql("UPDATE trip_route SET planned_geometry = CAST(? AS jsonb)").param(RouteJson.writeGeometry(COAST)).update();
        ways.found(finished, COAST, 567);
        var alerts = new JdbcAlertAdapter(jdbc, mockEvents());
        assertThat(roads(alerts)).hasSize(1);
        ways.save(f.accountA, ways.findByAccount(f.accountA).getFirst().id(), "By the coast");
        assertThat(roads(alerts)).hasSize(2);
    }

    @Test
    void aRouteThatGoesToAnotherPlaceLosesItsWays() {
        ways.found(finished, COAST, 567);
        var routes = new JdbcSavedRouteAdapter(jdbc);
        var coast = new RouteCalculation(COAST, 567, 500, CalculationType.TRUCK);
        Place renamed = new Place("New name", route.origin().lat(), route.origin().lon());
        routes.update(f.accountA, route.id(), "New name", renamed, route.destination(), coast);
        assertThat(ways.findByAccount(f.accountA)).hasSize(1);
        routes.update(f.accountA, route.id(), "New name", route.origin(), new Place("Loja", 3, 3), coast);
        assertThat(ways.findByAccount(f.accountA)).isEmpty();
    }

    @Test
    void theUpgradeCanRunManyTimes() throws Exception {
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-335.sql"));
        ways.found(finished, COAST, 567);
        jdbc.sql(upgrade).update();
        assertThat(ways.findByAccount(f.accountA)).hasSize(1);
    }

    private List<LineString> roads(JdbcAlertAdapter alerts) {
        return alerts.findMonitored().stream().filter(vehicle -> vehicle.id().equals(f.vehicleA1)).findFirst()
                .orElseThrow().road().lines();
    }

    private static ApplicationEventPublisher mockEvents() {
        return event -> { };
    }
}
