package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.EmergencyContact;
import java.time.Instant;

/** Outbound port for emailing the Personal emergency contact when an SOS is raised (FTW-186). */
public interface EmergencyEmailPort {
    default boolean isConfigured() {
        return true;
    }

    void sendSosAlert(EmergencyContact contact, String vehiclePlate, String trackingPath, Instant sentAt);
}
