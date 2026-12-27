package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class TripNoticesPostgresTests extends TripPostgresFixture {
    private static final Place FIRST_PLACE = new Place(null, 1, 1);
    private static final Place ON_THE_ROAD = new Place(null, 1.5, 1.5);

    /** The seed does not touch the events, so the ones of another test would still be there. */
    @BeforeEach
    void withoutEvents() {
        jdbc.sql("DELETE FROM outbox_event").update();
    }

    @Test
    void eachCustomerGetsTheLinkWhenItsRouteStarts() {
        var customers = new JdbcCustomerAdapter(jdbc);
        var ana = customers.create(f.accountA, "Ana", "ana@example.invalid", null);
        var luis = customers.create(f.accountA, "Luis", "luis@example.invalid", null);
        var id = plan(TripRoute.plan(route, ana, false), TripRoute.plan(route, luis, false)).id();
        var links = trips.links("admin-a", id);
        assertThat(notices()).isEmpty();

        trips.change(id, t -> t.start(now));
        var first = "[\"ana@example.invalid\"] https://fleet.test/track/" + links.getFirst().token();
        assertThat(notices()).containsExactly(first);

        // The second route starts alone: the vehicle waited at its first place and left.
        trips.change(id, t -> t.arrive(null, now));
        trips.change(id, t -> t.observe(FIRST_PLACE, now));
        assertThat(notices()).containsExactly(first);
        trips.change(id, t -> t.observe(ON_THE_ROAD, now.plusMinutes(3)));
        assertThat(notices()).containsExactly(first,
                "[\"luis@example.invalid\"] https://fleet.test/track/" + links.getLast().token());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void aCustomerWithoutEmailGetsNothing(String email) {
        var customer = new JdbcCustomerAdapter(jdbc).create(f.accountA, "Ana", email, null);
        var id = plan(TripRoute.plan(route, customer, false)).id();
        trips.change(id, t -> t.start(now));
        assertThat(notices()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"revoked = TRUE", "expires_at = now()"})
    void aLinkThatDoesNotWorkIsNotSent(String change) {
        var ana = new JdbcCustomerAdapter(jdbc).create(f.accountA, "Ana", "ana@example.invalid", null);
        var id = plan(TripRoute.plan(route, ana, false)).id();
        jdbc.sql("UPDATE share_link SET " + change + " WHERE trip_id = ?").param(id).update();
        trips.change(id, t -> t.start(now));
        assertThat(notices()).isEmpty();
    }

    /** The email of the start always goes, also when somebody just sent the link. */
    @Test
    void aPersonSendsTheLinkOnceEachFiveMinutes() {
        var ana = new JdbcCustomerAdapter(jdbc).create(f.accountA, "Ana", "ana@example.invalid", null);
        var trip = plan(TripRoute.plan(route, ana, false));
        var first = trip.routes().getFirst().id();
        var url = "[\"ana@example.invalid\"] https://fleet.test/track/" + trips.links("admin-a", trip.id()).getFirst().token();

        assertThat(trips.emailLink(first)).isTrue();
        assertThat(trips.emailLink(first)).isFalse();
        jdbc.sql("UPDATE share_link SET emailed_at = now() - interval '5 minutes'").update();
        assertThat(trips.emailLink(first)).isTrue();
        assertThat(notices("CustomerLinkShared")).containsExactly(url, url);

        trips.change(trip.id(), t -> t.start(now));
        assertThat(notices()).containsExactly(url);
        assertThat(trips.emailLink(first)).isFalse();
    }

    private List<String> notices() {
        return notices("CustomerRouteStarted");
    }

    private List<String> notices(String type) {
        return jdbc.sql("""
                SELECT (data->>'recipients') || ' ' || (data->>'url') FROM outbox_event
                WHERE type = :type ORDER BY occurred_at
                """).param("type", type).query(String.class).list();
    }
}
