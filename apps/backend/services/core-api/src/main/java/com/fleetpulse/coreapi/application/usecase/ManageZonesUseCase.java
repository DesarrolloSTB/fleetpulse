package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.ZonePort;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The admin gives a name to the places of the account, in every plan (FTW-376). */
public class ManageZonesUseCase {
    /** What the admin writes. */
    public record Draft(String name, double lat, double lon, int radius, @Nullable ZoneNotice notice) {
    }

    private final TripAccess access;
    private final ZonePort zones;
    private final Clock clock;

    public ManageZonesUseCase(TripAccess access, ZonePort zones, Clock clock) {
        this.access = access;
        this.zones = zones;
        this.clock = clock;
    }

    public List<Zone> list(String subject) {
        return zones.findByAccount(access.requireAdminOfAnyPlan(subject).accountId());
    }

    public Zone create(String subject, Draft draft) {
        return zones.create(toZone(UUID.randomUUID(), subject, draft));
    }

    public Zone update(String subject, UUID zoneId, Draft draft) {
        return zones.update(toZone(zoneId, subject, draft))
                .orElseThrow(() -> new TripRejected(TripRejected.Reason.ZONE_NOT_FOUND));
    }

    public void delete(String subject, UUID zoneId) {
        if (!zones.delete(access.requireAdminOfAnyPlanWrite(subject).accountId(), zoneId)) {
            throw new TripRejected(TripRejected.Reason.ZONE_NOT_FOUND);
        }
    }

    private Zone toZone(UUID id, String subject, Draft draft) {
        return new Zone(id, access.requireAdminOfAnyPlanWrite(subject).accountId(), draft.name(), draft.lat(),
                draft.lon(), draft.radius(), draft.notice(), clock.instant());
    }
}
