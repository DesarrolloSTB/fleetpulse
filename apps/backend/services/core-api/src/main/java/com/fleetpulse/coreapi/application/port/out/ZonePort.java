package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.zone.Zone;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The zones of an account. A repeated name is rejected with ZONE_NAME_TAKEN. */
public interface ZonePort {
    List<Zone> findByAccount(UUID accountId);

    Zone create(Zone zone);

    /** When the circle changes, the vehicles inside are counted again and nobody is told. */
    Optional<Zone> update(Zone zone);

    boolean delete(UUID accountId, UUID zoneId);
}
