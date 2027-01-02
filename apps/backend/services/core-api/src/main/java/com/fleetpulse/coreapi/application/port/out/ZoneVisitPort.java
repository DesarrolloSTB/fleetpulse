package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.zone.TrackedVehicle;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneVisit;
import java.time.Instant;
import java.util.List;

/** Which vehicles are in which zones. With several replicas, only the one that changed the row gets true. */
public interface ZoneVisitPort {

    List<Zone> findZones();

    /** The active vehicles of the accounts that have zones. */
    List<TrackedVehicle> findVehicles();

    List<ZoneVisit> findOpen();

    void open(ZoneVisit visit);

    boolean confirm(ZoneVisit visit);

    void forget(ZoneVisit visit);

    boolean close(ZoneVisit visit, Instant leftAt);
}
