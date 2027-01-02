package com.fleetpulse.coreapi.adapters.in.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fleetpulse.coreapi.adapters.out.persistence.JdbcShareLinkAdapterTests;
import com.fleetpulse.coreapi.application.port.out.AddressPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.PrivateTrackPort;
import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import com.fleetpulse.coreapi.domain.place.Address;
import com.fleetpulse.coreapi.domain.tracking.PrivateTrack;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.Movement;
import com.fleetpulse.coreapi.domain.vehicle.Signal;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The real security chain and JDBC adapter, with the clock fixed one minute before the links expire. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:public-track-test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PublicTrackTests {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private AddressPort addresses;

    private static final String NOW_ROUTE = "{\"type\":\"LineString\",\"coordinates\":[[-78.12,0.35],[-78.49,-0.22]]}";
    private static final String NEXT_ROUTE = "{\"type\":\"LineString\",\"coordinates\":[[-78.49,-0.22],[-78.62,-1.24]]}";

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        ResolvePublicTrackUseCase fixedClockUseCase(ShareLinkPort shareLinks) {
            // Speed and heading unknown: the JSON must leave them out.
            LiveStatePort liveState = (id, now) -> Optional.of(new LiveState(-0.22, -78.49, null, null, null,
                    Instant.parse("2026-12-10T17:58:00Z"), false, VehicleStatus.TRACKING_STOPPED,
                    Instant.parse("2026-12-10T17:58:30Z"), Instant.parse("2026-12-10T17:58:00Z"), 80, true,
                    Signal.GOOD, Signal.WEAK,
                    new Movement(true, Instant.parse("2026-12-10T17:50:00Z"))));
            var details = new PrivateTrack("Carlos M.", "0990000002", Instant.parse("2026-12-10T15:00:00Z"), true,
                    Instant.parse("2026-12-10T17:57:00Z"));
            var privateTracks = mock(PrivateTrackPort.class);
            when(privateTracks.find(JdbcShareLinkAdapterTests.VEHICLE)).thenReturn(details);
            when(privateTracks.route(JdbcShareLinkAdapterTests.VEHICLE, RouteStatus.ACTIVE)).thenReturn(Optional.of(NOW_ROUTE));
            when(privateTracks.route(JdbcShareLinkAdapterTests.VEHICLE, RouteStatus.PLANNED)).thenReturn(Optional.of(NEXT_ROUTE));
            return new ResolvePublicTrackUseCase(shareLinks, liveState, privateTracks, mock(VehicleHistoryPort.class), Clock
                    .fixed(JdbcShareLinkAdapterTests.EXPIRES.minusSeconds(60), ZoneOffset.UTC));
        }
    }

    @BeforeAll
    void seedDatabase() {
        JdbcShareLinkAdapterTests.seedLinks(jdbc);
        jdbc.sql("INSERT INTO share_link (id, token, kind, vehicle_id, expires_at, revoked, created_at) VALUES (?, 'private-link', 'VEHICLE', ?, ?, FALSE, ?)")
                .params(UUID.randomUUID(), JdbcShareLinkAdapterTests.VEHICLE, JdbcShareLinkAdapterTests.EXPIRES.atOffset(ZoneOffset.UTC),
                        JdbcShareLinkAdapterTests.EXPIRES.minusSeconds(600).atOffset(ZoneOffset.UTC)).update();
        UUID trip = UUID.randomUUID();
        UUID customer = UUID.randomUUID();
        UUID waiting = UUID.randomUUID();
        jdbc.sql("INSERT INTO trip VALUES (?, ?, 'ACTIVE')").params(trip, JdbcShareLinkAdapterTests.VEHICLE).update();
        jdbc.sql("""
                INSERT INTO trip_route (id, trip_id, customer_id, position, status, planned_geometry)
                VALUES (?, ?, ?, 0, 'ACTIVE', '{"type":"LineString","coordinates":[[-78.12,0.35],[-78.3,0.1],[-78.49,-0.22]]}')
                """).params(UUID.randomUUID(), trip, customer).update();
        jdbc.sql("INSERT INTO share_link (id, token, kind, trip_id, vehicle_id, created_by, expires_at, revoked, customer_id) VALUES (?, 'active-trip-link', 'TRIP', ?, NULL, NULL, ?, FALSE, ?)")
                .params(UUID.randomUUID(), trip, JdbcShareLinkAdapterTests.EXPIRES.atOffset(ZoneOffset.UTC), customer).update();
        jdbc.sql("""
                INSERT INTO trip_route (id, trip_id, customer_id, position, status, planned_geometry)
                VALUES (?, ?, ?, 1, 'PLANNED', '{"type":"LineString","coordinates":[[-78.49,-0.22],[-79.0,-2.9]]}')
                """).params(UUID.randomUUID(), trip, waiting).update();
        jdbc.sql("INSERT INTO share_link (id, token, kind, trip_id, vehicle_id, created_by, expires_at, revoked, customer_id) VALUES (?, 'waiting-trip-link', 'TRIP', ?, NULL, NULL, ?, FALSE, ?)")
                .params(UUID.randomUUID(), trip, JdbcShareLinkAdapterTests.EXPIRES.atOffset(ZoneOffset.UTC), waiting).update();
    }

    @Test
    void validLinkIsPublicAndReturnsTheVehicle() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "vehicle-link"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("VEHICLE"))
                .andExpect(jsonPath("$.plate").value("T-100"))
                .andExpect(jsonPath("$.vehicleType").value("TRUCK"))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-10T18:00:00Z"))
                .andExpect(jsonPath("$.tripStatus").doesNotExist())
                .andExpect(jsonPath("$.live.lat").value(-0.22))
                .andExpect(jsonPath("$.live.recordedAt").value("2026-12-10T17:58:00Z"))
                .andExpect(jsonPath("$.live.stoppedAt").value("2026-12-10T17:58:30Z"))
                .andExpect(jsonPath("$.live.status").value("TRACKING_STOPPED"))
                .andExpect(jsonPath("$.live.online").value(false))
                .andExpect(jsonPath("$.live.speed").doesNotExist())
                .andExpect(jsonPath("$.live.battery").doesNotExist())
                .andExpect(jsonPath("$.live.gpsSignal").doesNotExist())
                .andExpect(jsonPath("$.live.mobileSignal").doesNotExist())
                .andExpect(jsonPath("$.live.movement.moving").value(true))
                .andExpect(jsonPath("$.live.movement.since").doesNotExist())
                .andExpect(jsonPath("$.live.powered").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void aPrivateLinkHasTheDriverTheTripAndTheOpenSos() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "private-link"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("VEHICLE"))
                .andExpect(jsonPath("$.live.gpsSignal").value("GOOD"))
                .andExpect(jsonPath("$.live.movement.since").value("2026-12-10T17:50:00Z"))
                .andExpect(jsonPath("$.live.battery").doesNotExist())
                .andExpect(jsonPath("$.live.powered").doesNotExist())
                .andExpect(jsonPath("$.details.driverName").value("Carlos M."))
                .andExpect(jsonPath("$.details.driverPhone").value("0990000002"))
                .andExpect(jsonPath("$.details.tripStartedAt").value("2026-12-10T15:00:00Z"))
                .andExpect(jsonPath("$.details.hasNextTrip").value(true))
                .andExpect(jsonPath("$.details.untilArrival").value(false))
                .andExpect(jsonPath("$.details.sosAt").value("2026-12-10T17:57:00Z"));
        mvc.perform(get("/api/public/track/{token}/route", "private-link")).andExpect(jsonPath("$.coordinates[0][1]").value(0.35));
        mvc.perform(get("/api/public/track/{token}/positions", "private-link"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coordinates").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @ParameterizedTest
    @CsvSource({"DESTINATION, -0.22, -78.49", "NEXT_ORIGIN, -0.22, -78.49", "NEXT_DESTINATION, -1.24, -78.62"})
    void aPrivateLinkAlsoHasTheStreetsOfTheNextTrip(String of, double lat, double lon) throws Exception {
        when(addresses.find(lat, lon)).thenReturn(new Address(null, null, null, "Ambato", null));

        mvc.perform(get("/api/public/track/{token}/address", "private-link").param("of", of))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Ambato"));
        mvc.perform(get("/api/public/track/{token}/address", "vehicle-link").param("of", of)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"vehicle-link", "active-trip-link"})
    void onlyAPrivateLinkHasTheWay(String token) throws Exception {
        mvc.perform(get("/api/public/track/{token}/positions", token)).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/track/{token}/address", token).param("of", "NEXT_DESTINATION")).andExpect(status().isNotFound());
    }

    @Test
    void expiredLinkIsGone() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "expired-link"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("LINK_EXPIRED"));
    }

    @Test
    void linkOfAnEndedTripIsGone() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "ended-trip-link"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("TRIP_ENDED"));
    }

    @Test
    void revokedLinkIsGone() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "trip-link"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("LINK_REVOKED"));
    }

    @Test
    void unknownLinkIsNotFound() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LINK_NOT_FOUND"));
    }

    @Test
    void theStreetIsTheOneOfThePositionThatTheLinkShows() throws Exception {
        when(addresses.find(-0.22, -78.49)).thenReturn(new Address("Avenida Amazonas", null, null, "Quito", null));

        mvc.perform(get("/api/public/track/{token}/address", "vehicle-link"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.street").value("Avenida Amazonas"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @ParameterizedTest
    @CsvSource({"ORIGIN, 0.35, -78.12", "DESTINATION, -0.22, -78.49"})
    void aTripLinkHasTheStreetsOfTheEndsOfItsRoute(String of, double lat, double lon) throws Exception {
        when(addresses.find(lat, lon)).thenReturn(new Address("Calle Sucre", null, null, null, null));

        mvc.perform(get("/api/public/track/{token}/address", "active-trip-link").param("of", of))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.street").value("Calle Sucre"));
        mvc.perform(get("/api/public/track/{token}/address", "vehicle-link").param("of", of))
                .andExpect(status().isNotFound());
    }

    @Test
    void anExpiredLinkNeverAsksForAStreet() throws Exception {
        mvc.perform(get("/api/public/track/{token}/address", "expired-link")).andExpect(status().isGone());
        verifyNoInteractions(addresses);
    }

    @Test
    void aTripThatWaitsShowsItsOwnPathButNotTheVehicle() throws Exception {
        mvc.perform(get("/api/public/track/{token}", "waiting-trip-link"))
                .andExpect(jsonPath("$.tripStatus").value("PLANNED"))
                .andExpect(jsonPath("$.live").doesNotExist());
        mvc.perform(get("/api/public/track/{token}/route", "waiting-trip-link"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coordinates.length()").value(2))
                .andExpect(jsonPath("$.coordinates[1][1]").value(-2.9));
    }

    @Test
    void vehicleLinkHasNoTripRoute() throws Exception {
        mvc.perform(get("/api/public/track/{token}/route", "vehicle-link"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));
    }
}
