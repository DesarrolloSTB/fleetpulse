package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected.Reason;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageVehicleShareLinksUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    private static final Instant EXPIRES = NOW.plusSeconds(3600);
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final UUID VEHICLE_ID = UUID.randomUUID();
    private static final VehicleSummary VEHICLE = new VehicleSummary(
            VEHICLE_ID, "PBA-100", VehicleType.TRUCK, "Hino", null, List.of(),
            new GpsDeviceInfo("123456789012345", "GT06", "INSTALLED"));

    private final List<AuditEvent> events = new ArrayList<>();
    private final FakeShareLinks shareLinks = new FakeShareLinks();

    @Test
    void adminCanCreateListAndRevokeForAnyAccountVehicle() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", AccountStatus.ACTIVE, false), true);

        VehicleShareLink created = useCase.create("admin-sub", VEHICLE_ID, EXPIRES);
        assertThat(created.token()).isEqualTo("tok-1");
        assertThat(useCase.list("admin-sub", VEHICLE_ID).links()).containsExactly(created);

        useCase.revoke("admin-sub", VEHICLE_ID, created.id());
        assertThat(events).extracting(AuditEvent::action)
                .containsExactly(AuditEvent.Action.SHARE_LINK_CREATED, AuditEvent.Action.SHARE_LINK_REVOKED);
        assertThat(events).allSatisfy(event -> {
            assertThat(event.targetId()).isEqualTo(created.id());
            assertThat(event.actorId()).isEqualTo("admin-sub");
            assertThat(event.accountId()).isEqualTo(ACCOUNT_ID);
        });
        assertThat(shareLinks.revokedIds).containsExactly(created.id());
    }

    @Test
    void driverWithFlagAllowedAndWithoutFlagRejected403() {
        var allowed = useCase(profile("DRIVER", AccountStatus.ACTIVE, true), true);
        VehicleShareLink created = allowed.create("driver-sub", VEHICLE_ID, EXPIRES);
        assertThat(created.vehicleId()).isEqualTo(VEHICLE_ID);
        assertThat(shareLinks.lastCreatedBy).isNotNull();

        var forbidden = useCase(profile("DRIVER", AccountStatus.ACTIVE, false), true);
        assertThatThrownBy(() -> forbidden.create("driver-sub", VEHICLE_ID, EXPIRES))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.SHARE_LINKS_NOT_ALLOWED));
        assertThatThrownBy(() -> forbidden.list("driver-sub", VEHICLE_ID))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.SHARE_LINKS_NOT_ALLOWED));
        assertThatThrownBy(() -> forbidden.revoke("driver-sub", VEHICLE_ID, created.id()))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.SHARE_LINKS_NOT_ALLOWED));
    }

    @Test
    void anAdminSeesAndRemovesEveryLinkAndADriverOnlyTheirOwn() {
        var driver = profile("DRIVER", AccountStatus.ACTIVE, true);
        var own = useCase(driver, true);
        UUID link = own.create("driver-sub", VEHICLE_ID, EXPIRES).id();

        own.list("driver-sub", VEHICLE_ID);
        own.revoke("driver-sub", VEHICLE_ID, link);
        assertThat(shareLinks.askedOwners).containsExactly(driver.userId(), driver.userId());

        shareLinks.askedOwners.clear();
        var admin = useCase(profile("ACCOUNT_ADMIN", AccountStatus.ACTIVE, false), true);
        admin.list("admin-sub", VEHICLE_ID);
        admin.revoke("admin-sub", VEHICLE_ID, link);
        assertThat(shareLinks.askedOwners).containsExactly(null, null);
    }

    @Test
    void aLinkUntilTheArrivalFollowsTheOpenTripAndNeedsOne() {
        var useCase = useCase(profile("DRIVER", AccountStatus.ACTIVE, true), true);
        assertThatThrownBy(() -> useCase.createUntilArrival("driver-sub", VEHICLE_ID))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.NO_OPEN_TRIP));

        shareLinks.openRoute = UUID.randomUUID();
        VehicleShareLink created = useCase.createUntilArrival("driver-sub", VEHICLE_ID);

        assertThat(shareLinks.lastUntilRoute).isEqualTo(shareLinks.openRoute);
        assertThat(created.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
    }

    @Test
    void vehicleOfAnotherAccountOrUnassignedReturnsNotFound() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", AccountStatus.ACTIVE, true), false);

        assertThatThrownBy(() -> useCase.create("admin-sub", VEHICLE_ID, EXPIRES))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.VEHICLE_NOT_FOUND));
    }

    @Test
    void readOnlyAccountCannotCreateOrRevoke() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", AccountStatus.READ_ONLY, true), true);

        assertThatThrownBy(() -> useCase.create("admin-sub", VEHICLE_ID, EXPIRES))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.ACCOUNT_READ_ONLY));
        assertThatThrownBy(() -> useCase.revoke("admin-sub", VEHICLE_ID, UUID.randomUUID()))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.ACCOUNT_READ_ONLY));
    }

    @Test
    void nonFutureExpiryIsRejected() {
        var useCase = useCase(profile("ACCOUNT_ADMIN", AccountStatus.ACTIVE, true), true);

        assertThatThrownBy(() -> useCase.create("admin-sub", VEHICLE_ID, NOW))
                .isInstanceOfSatisfying(ShareLinkRejected.class,
                        err -> assertThat(err.reason()).isEqualTo(Reason.INVALID_EXPIRY));
    }

    private ManageVehicleShareLinksUseCase useCase(UserProfile profile, boolean vehicleVisible) {
        UserProfilePort profiles = subject -> Optional.of(profile);
        VehicleCatalogPort catalog = subject -> vehicleVisible ? List.of(VEHICLE) : List.of();
        return new ManageVehicleShareLinksUseCase(
                profiles, catalog, shareLinks, Clock.fixed(NOW, ZoneOffset.UTC), () -> "tok-1", events::add);
    }

    private static UserProfile profile(String role, AccountStatus status, boolean canShareLinks) {
        return new UserProfile(UUID.randomUUID(), ACCOUNT_ID, "User", role, Plan.FLEET, status, canShareLinks);
    }

    private static final class FakeShareLinks implements ShareLinkPort {
        final List<VehicleShareLink> saved = new ArrayList<>();
        final List<UUID> revokedIds = new ArrayList<>();
        final List<UUID> askedOwners = new ArrayList<>();
        UUID lastCreatedBy;
        UUID lastUntilRoute;
        UUID openRoute;

        @Override
        public Optional<ShareLink> findByToken(String token) {
            return Optional.empty();
        }

        @Override
        public VehicleShareLink save(UUID vehicleId, String token, Instant expiresAt, UUID createdBy, UUID untilRoute) {
            this.lastCreatedBy = createdBy;
            this.lastUntilRoute = untilRoute;
            VehicleShareLink link = new VehicleShareLink(UUID.randomUUID(), token, "VEHICLE", vehicleId, expiresAt, false, null, createdBy, "User");
            saved.add(link);
            return link;
        }

        @Override
        public Optional<UUID> findOpenRoute(UUID vehicleId) {
            return Optional.ofNullable(openRoute);
        }

        @Override
        public List<VehicleShareLink> listActiveByVehicle(UUID vehicleId, Instant now, UUID createdBy) {
            askedOwners.add(createdBy);
            return saved.stream().filter(l -> l.vehicleId().equals(vehicleId) && !l.revoked()).toList();
        }

        @Override
        public boolean revoke(UUID vehicleId, UUID linkId, UUID createdBy) {
            askedOwners.add(createdBy);
            revokedIds.add(linkId);
            return saved.stream().anyMatch(l -> l.id().equals(linkId) && l.vehicleId().equals(vehicleId));
        }
    }
}
