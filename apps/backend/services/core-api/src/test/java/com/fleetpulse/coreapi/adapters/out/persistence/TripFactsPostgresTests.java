package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.trip.RouteFacts;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.nio.file.Files;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The driver and the totals of each trip from A to B (FTW-308). */
class TripFactsPostgresTests extends TripPostgresFixture {
    @Test
    void theTripKeepsTheDriverOfItsStart() {
        var trip = plan(leg(), leg());
        assertThat(trips.change(trip.id(), t -> t.start(now)).routes()).extracting(route -> route.facts().driverName())
                .containsExactly("driver-a", null);
        trips.change(trip.id(), t -> t.arrive(null, now));
        jdbc.sql("UPDATE vehicle SET driver_id = NULL WHERE id = ?").param(f.vehicleA1).update();
        trips.change(trip.id(), t -> t.start(now));
        assertThat(trips.get("admin-a", trip.id()).routes()).extracting(route -> route.facts().driverName())
                .containsExactly("driver-a", null);
    }

    @Test
    void theTotalsAreSavedOnlyOnce() {
        var route = arrived();
        var utc = now.withOffsetSameInstant(ZoneOffset.UTC);
        assertThat(trips.toMeasure(now.minusSeconds(1))).isEmpty();
        assertThat(trips.toMeasure(now)).containsExactly(
                new FinishedRoute(route.id(), f.accountA, f.vehicleA1, utc.minusHours(1), utc, null, false));
        trips.measured(route.id(), 44.5, 40.0);
        assertThat(trips.toMeasure(now)).isEmpty();
        TripRoute saved = trips.list("admin-a", null).getFirst().routes().getFirst();
        assertThat(saved.facts()).isEqualTo(new RouteFacts("driver-a", 44.5, 40.0, null, null));
        assertThat(saved.stoppedMinutes()).isEqualTo(20);
    }

    @Test
    void theUpgradeLeavesTheOldTripsWithoutTotals() throws Exception {
        arrived();
        jdbc.sql("""
                ALTER TABLE trip_route DROP COLUMN driver_name, DROP COLUMN distance_km, DROP COLUMN moving_minutes,
                    DROP COLUMN measured
                """).update();
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-308.sql"));
        jdbc.sql(upgrade).update();
        UUID recent = arrived().id();
        jdbc.sql(upgrade).update();
        assertThat(trips.toMeasure(now)).extracting(FinishedRoute::id).containsExactly(recent);
    }

    private TripRoute arrived() {
        UUID trip = plan(leg()).id();
        trips.change(trip, t -> t.start(now.minusHours(1)));
        return trips.change(trip, t -> t.arrive(null, now)).routes().getFirst();
    }
}
