package com.fleetpulse.coreapi.application.port.out;

import java.time.Instant;

/** Domain events saved with the business change and sent later (FTW-68). */
public interface OutboxPort {
    /** Sends the oldest event that is due. False: there is none, or n8n did not take it. */
    boolean publishNext();

    int deleteSentBefore(Instant cutoff);
}
