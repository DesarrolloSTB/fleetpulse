package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TripLinksPostgresTests extends TripPostgresFixture {
    private final LiveStatePort positions = mock(LiveStatePort.class);
    private ResolvePublicTrackUseCase tracking;

    @BeforeEach
    void tracking() {
        tracking = new ResolvePublicTrackUseCase(new JdbcShareLinkAdapter(jdbc), positions,
                new JdbcPrivateTrackAdapter(jdbc), mock(VehicleHistoryPort.class), Clock.systemUTC());
    }

    @Test
    void linkFollowsOnlyItsCustomersRoutes() {
        var other = new JdbcCustomerAdapter(jdbc).create(f.accountA, "Other", null, null);
        var middle = TripRoute.plan(route, other, false);
        var id = plan(leg(), middle, leg()).id();
        var links = trips.links("admin-a", id);
        assertThat(links).extracting(TripLink::customerName).containsExactly("Client", "Other");
        var token = links.getFirst().token();
        var last = TripRoute.plan(route, customer, true);
        trips.change(id, t -> t.withPending(List.of(leg(), middle, last), now));
        assertThat(trips.links("admin-a", id)).isEqualTo(links);
        trips.change(id, t -> t.start(now));
        trips.change(id, t -> t.arrive(null, now));
        trips.change(id, t -> t.start(now));
        assertThat(tracking.execute(token).link().tripStatus()).isEqualTo("PLANNED");
        showsThePathOf(token, last);
        verifyNoInteractions(positions);
        trips.change(id, t -> t.arrive(null, now));
        trips.change(id, t -> t.start(now));
        assertThat(tracking.execute(token).link().tripStatus()).isEqualTo("ACTIVE");
        verify(positions).findLiveState(eq(f.vehicleA1), any());
        showsThePathOf(token, last);
        var lastArrival = now.plusHours(2);
        trips.change(id, t -> t.arrive(null, lastArrival));
        var arrived = tracking.execute(token).link();
        assertThat(arrived.tripStatus()).isEqualTo("ARRIVED");
        assertThat(arrived.arrivedAt()).isEqualTo(lastArrival.toInstant());
        showsThePathOf(token, last);
        verifyNoMoreInteractions(positions);
        trips.change(id, t -> t.end(lastArrival));
        gone(token);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void removingOrCancelingTheOnlyCustomerRouteExpiresItsLink(boolean remove) {
        var anonymous = TripRoute.plan(route, null, false);
        var id = plan(leg(), anonymous).id();
        var token = trips.links("admin-a", id).getFirst().token();
        if (remove) {
            trips.change(id, t -> t.withPending(List.of(anonymous), now));
        } else {
            trips.change(id, t -> t.start(now));
            trips.change(id, t -> t.cancelRoute(null, now));
        }
        gone(token);
    }

    @Test
    void theLinkOfACustomerEndsADayAfterTheirArrivalAlsoWhenTheVehicleGoesOn() {
        var id = plan(leg(), TripRoute.plan(route, null, false)).id();
        var token = trips.links("admin-a", id).getFirst().token();
        trips.change(id, t -> t.start(now));
        trips.change(id, t -> t.arrive(null, now));
        assertThat(tracking.execute(token).link().tripStatus()).isEqualTo("ARRIVED");
        jdbc.sql("UPDATE trip_route SET arrived_at = now() - interval '25 hours' WHERE status = 'ARRIVED'").update();
        gone(token);
    }

    private void showsThePathOf(String token, TripRoute expected) {
        assertThat(jdbc.sql("SELECT CAST(? AS jsonb) = planned_geometry FROM trip_route WHERE id = ?")
                .params(tracking.route(token, false), expected.id()).query(Boolean.class).single()).isTrue();
    }

    private void gone(String token) {
        assertThatThrownBy(() -> tracking.execute(token)).isInstanceOf(ResolvePublicTrackUseCase.LinkGoneException.class);
        assertThatThrownBy(() -> tracking.route(token, false)).isInstanceOf(ResolvePublicTrackUseCase.LinkGoneException.class);
    }

    @Test
    void anonymousRouteCreatesNoLink() {
        plan(TripRoute.plan(route, null, false));
        assertThat(jdbc.sql("SELECT count(*) FROM share_link").query(Integer.class).single()).isZero();
    }
}
