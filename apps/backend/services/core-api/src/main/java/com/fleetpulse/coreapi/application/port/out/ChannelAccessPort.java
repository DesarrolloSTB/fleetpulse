package com.fleetpulse.coreapi.application.port.out;

import java.util.UUID;

/** Who may read the live channels of a whole account or vehicle alerts (FTW-60, FTW-186, Confluence 4.7). */
public interface ChannelAccessPort {
    boolean isAccountAdmin(String subject, UUID accountId);

    boolean isVehicleOwner(String subject, UUID vehicleId);
}
