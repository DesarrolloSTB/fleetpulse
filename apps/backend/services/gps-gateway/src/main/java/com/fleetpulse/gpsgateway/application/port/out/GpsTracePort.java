package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.backup.PhoneTrace;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Last signs of the GPS of a vehicle and of its backup phone (FTW-289). */
public interface GpsTracePort {
    GpsTrace find(UUID vehicleId);

    /** The GPS sent something: a position, or only the state of the engine. */
    void gpsSeen(UUID vehicleId, Instant now, @Nullable Position position, @Nullable Boolean ignition);

    void savePhone(UUID vehicleId, PhoneTrace phone);

    /** Last sign of the phone, for the panel of the vehicle (FTW-353). No time: the driver turned it off. */
    void phoneSeen(UUID vehicleId, @Nullable Instant at, boolean withVehicle);
}
