package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The private link on the real schema: what it shows, when it ends and who sees it (FTW-346). */
class PrivateLinkPostgresTests extends TripPostgresFixture {
    private JdbcShareLinkAdapter links;
    private JdbcPrivateTrackAdapter tracks;
    private Instant tomorrow;

    @BeforeEach
    void adapters() {
        links = new JdbcShareLinkAdapter(jdbc);
        tracks = new JdbcPrivateTrackAdapter(jdbc);
        tomorrow = now.plusDays(1).toInstant();
    }

    @Test
    void showsTheDriverTheTripOfNowTheNextOneAndOnlyAnOpenSos() {
        assertThat(tracks.find(f.vehicleA1)).satisfies(track -> {
            assertThat(track.driverName()).isEqualTo("driver-a");
            assertThat(track.tripStartedAt()).isNull();
            assertThat(track.hasNextTrip()).isFalse();
        });

        plan(leg(), leg());
        jdbc.sql("UPDATE trip_route SET status = 'ACTIVE', started_at = ? WHERE position = 1").param(now).update();
        jdbc.sql("INSERT INTO alert (vehicle_id, type, started_at) VALUES (?, 'SOS', ?)").params(f.vehicleA1, now).update();
        assertThat(tracks.find(f.vehicleA1)).satisfies(track -> {
            assertThat(track.driverPhone()).isEqualTo("+593991112222");
            assertThat(track.tripStartedAt()).isEqualTo(now.toInstant());
            assertThat(track.hasNextTrip()).isTrue();
            assertThat(track.sosAt()).isEqualTo(now.toInstant());
        });
        assertThat(tracks.route(f.vehicleA1, RouteStatus.ACTIVE)).get().asString().contains("LineString");
        assertThat(tracks.route(f.vehicleA1, RouteStatus.PLANNED)).isPresent();
        assertThat(tracks.route(f.vehicleA2, RouteStatus.ACTIVE)).isEmpty();

        jdbc.sql("UPDATE alert SET closed_at = now()").update();
        assertThat(tracks.find(f.vehicleA1).sosAt()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ARRIVED", "CANCELED"})
    void aLinkUntilTheArrivalEndsWithItsTrip(String end) {
        plan(leg(), leg());
        UUID next = links.findOpenRoute(f.vehicleA1).orElseThrow();
        jdbc.sql("UPDATE trip_route SET status = 'ACTIVE' WHERE id = ?").param(next).update();
        assertThat(links.findOpenRoute(f.vehicleA1)).contains(next);
        links.save(f.vehicleA1, "until", tomorrow, f.driverA, next);
        assertThat(find("until").personal()).satisfies(link -> assertThat(link.untilArrival()).isTrue());
        assertThat(links.listActiveByVehicle(f.vehicleA1, Instant.now(), null))
                .extracting(VehicleShareLink::arrivalPlace).containsExactly("");

        jdbc.sql("UPDATE trip_route SET status = ? WHERE id = ?").params(end, next).update();

        assertThat(find("until").unavailableAt(Instant.now())).isEqualTo(ShareLink.Unavailable.TRIP_ENDED);
        assertThat(links.listActiveByVehicle(f.vehicleA1, Instant.now(), null)).isEmpty();
    }

    @Test
    void aUserSeesAndRemovesOnlyTheirOwnLinks() {
        UUID driverLink = links.save(f.vehicleA1, "of-driver", tomorrow, f.driverA, null).id();
        links.save(f.vehicleA1, "of-owner", tomorrow, f.ownerA, null);

        assertThat(links.listActiveByVehicle(f.vehicleA1, Instant.now(), f.ownerA))
                .extracting(VehicleShareLink::createdByName).containsExactly("owner-a");
        assertThat(links.listActiveByVehicle(f.vehicleA1, Instant.now(), null)).hasSize(2);
        assertThat(links.revoke(f.vehicleA1, driverLink, f.ownerA)).isFalse();
        assertThat(links.revoke(f.vehicleA1, driverLink, null)).isTrue();
    }

    @Test
    void aLinkFromBeforeTheUpgradeKeepsShowingOnlyTheVehicle() throws IOException {
        jdbc.sql("ALTER TABLE share_link DROP COLUMN created_at, DROP COLUMN until_route_id").update();
        jdbc.sql("INSERT INTO share_link (token, kind, vehicle_id, expires_at) VALUES ('old', 'VEHICLE', ?, now() + interval '1 day')")
                .param(f.vehicleA1).update();
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().getParent().resolve("upgrade-ftw-346.sql"));

        jdbc.sql(upgrade).update();
        links.save(f.vehicleA1, "new", tomorrow, f.driverA, null);
        jdbc.sql(upgrade).update();

        assertThat(find("old").personal()).isNull();
        assertThat(find("new").personal()).satisfies(link -> assertThat(link.accountId()).isEqualTo(f.accountA));
    }

    private ShareLink find(String token) {
        return links.findByToken(token).orElseThrow();
    }
}
