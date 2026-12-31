package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Delivery and escalation notices for SOS alerts (FTW-252). */
public interface SosNoticePort {

    void markPublished(UUID alertId, Instant publishedAt);

    List<SosAlert> findUndeliveredOpenSos(int limit);

    int escalateUnattended(int limit);

    List<UUID> findUnnotifiedOpenPersonalSos(int limit);

    boolean notifyEmergencyContact(UUID alertId, String token, @Nullable UUID createdBy, Instant notifiedAt);
}
