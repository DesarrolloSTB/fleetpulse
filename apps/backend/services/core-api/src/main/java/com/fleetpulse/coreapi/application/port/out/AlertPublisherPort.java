package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.SosAlert;

/** Publishes SOS alerts to the real-time notification channel (FTW-186). */
public interface AlertPublisherPort {
    void publishSos(SosAlert alert);
}
