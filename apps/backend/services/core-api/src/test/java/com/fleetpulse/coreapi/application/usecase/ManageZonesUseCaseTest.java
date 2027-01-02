package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.application.port.out.ZonePort;
import com.fleetpulse.coreapi.application.usecase.TripRejected.Reason;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.zone.Zone;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class ManageZonesUseCaseTest {
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");
    private static final ManageZonesUseCase.Draft DRAFT = new ManageZonesUseCase.Draft("Home", 0, 0, 100, null);
    private final FakeZones zones = new FakeZones();

    @Test
    void personalAdminCreatesAZone() {
        var useCase = useCase("ACCOUNT_ADMIN", AccountStatus.ACTIVE);
        Zone zone = useCase.create("admin", DRAFT);
        assertThat(zone.accountId()).isEqualTo(ACCOUNT);
        assertThat(zone.placedAt()).isEqualTo(NOW);
        assertThat(useCase.list("admin")).containsExactly(zone);
    }

    @Test
    void driverCannotManageZones() {
        assertRejected(() -> useCase("DRIVER", AccountStatus.ACTIVE).create("driver", DRAFT),
                Reason.ROLE_NOT_ALLOWED);
    }

    @Test
    void readOnlyAccountCanListButCannotWrite() {
        var useCase = useCase("ACCOUNT_ADMIN", AccountStatus.READ_ONLY);
        Zone existing = new Zone(UUID.randomUUID(), ACCOUNT, "Existing", 0, 0, 100, null, NOW);
        zones.rows.add(existing);
        assertThat(useCase.list("admin")).containsExactly(existing);
        assertRejected(() -> useCase.create("admin", DRAFT), Reason.ACCOUNT_READ_ONLY);
        assertRejected(() -> useCase.update("admin", existing.id(), DRAFT), Reason.ACCOUNT_READ_ONLY);
        assertRejected(() -> useCase.delete("admin", existing.id()), Reason.ACCOUNT_READ_ONLY);
    }

    @Test
    void unknownZonesCannotBeUpdatedOrDeleted() {
        var useCase = useCase("ACCOUNT_ADMIN", AccountStatus.ACTIVE);
        UUID missing = UUID.randomUUID();
        assertRejected(() -> useCase.update("admin", missing, DRAFT), Reason.ZONE_NOT_FOUND);
        assertRejected(() -> useCase.delete("admin", missing), Reason.ZONE_NOT_FOUND);
    }

    private ManageZonesUseCase useCase(String role, AccountStatus status) {
        UserProfile profile = new UserProfile(UUID.randomUUID(), ACCOUNT, "User", role, Plan.PERSONAL, status, true);
        return new ManageZonesUseCase(new TripAccess(subject -> Optional.of(profile)), zones,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static void assertRejected(ThrowingCallable action, Reason reason) {
        assertThatThrownBy(action).isInstanceOfSatisfying(TripRejected.class,
                error -> assertThat(error.reason()).isEqualTo(reason));
    }

    private static final class FakeZones implements ZonePort {
        final List<Zone> rows = new ArrayList<>();

        @Override public List<Zone> findByAccount(UUID account) {
            return rows.stream().filter(zone -> zone.accountId().equals(account)).toList();
        }
        @Override public Zone create(Zone zone) {
            rows.add(zone);
            return zone;
        }
        @Override public Optional<Zone> update(Zone zone) {
            int index = -1;
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).id().equals(zone.id()) && rows.get(i).accountId().equals(zone.accountId())) index = i;
            }
            if (index < 0) return Optional.empty();
            rows.set(index, zone);
            return Optional.of(zone);
        }
        @Override public boolean delete(UUID account, UUID id) {
            return rows.removeIf(zone -> zone.accountId().equals(account) && zone.id().equals(id));
        }
    }
}
