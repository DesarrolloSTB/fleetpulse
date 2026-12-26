package com.fleetpulse.assistant.application.port.out;

import com.fleetpulse.assistant.domain.mcp.AlertSnapshot;
import com.fleetpulse.assistant.domain.mcp.CallerContext;
import com.fleetpulse.assistant.domain.mcp.TripSnapshot;
import com.fleetpulse.assistant.domain.mcp.VehicleSnapshot;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Read-only port for resolving the caller's tenant/plan and querying visible fleet state. */
public interface FleetReadPort {

    Optional<CallerContext> findCallerBySubject(String subject);

    List<VehicleSnapshot> listVehicles(CallerContext caller, int limit);

    Optional<VehicleSnapshot> findVehicleByPlate(CallerContext caller, String plate);

    List<AlertSnapshot> listAlerts(CallerContext caller, Instant from, Instant to, String type, int limit);

    List<TripSnapshot> listTrips(CallerContext caller, Instant from, Instant to, String status, int limit);
}
