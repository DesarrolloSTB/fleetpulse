package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Delivery and escalation notices for SOS alerts (FTW-252). */
public interface SosNoticePort {

    void markPublished(UUID alertId, Instant publishedAt);

    List<SosAlert> findUndeliveredOpenAppSos(int limit);

    int escalateUnattended(int limit);

    void markContactNotified(UUID alertId, Instant notifiedAt);
}
