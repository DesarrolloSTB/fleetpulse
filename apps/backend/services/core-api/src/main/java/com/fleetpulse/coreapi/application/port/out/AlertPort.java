package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import com.fleetpulse.coreapi.domain.alert.MonitoredVehicle;
import java.util.List;

public interface AlertPort {
    /** Every vehicle with its alert settings and the types it has open. */
    List<MonitoredVehicle> findMonitored();

    /** Saves the decision and announces only the alerts that this call opened or closed. */
    void apply(MonitoredVehicle vehicle, AlertPolicy.Decision decision);

    /** The newest 200 alerts of the vehicles this user can see. */
    List<Alert> findVisible(String subject, boolean onlyActive);
}
