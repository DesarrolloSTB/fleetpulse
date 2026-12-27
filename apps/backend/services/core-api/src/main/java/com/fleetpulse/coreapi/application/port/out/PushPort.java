package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.PushResult;
import com.fleetpulse.coreapi.domain.sos.SosCall;

/** Wakes up the app of a phone (FTW-120). */
public interface PushPort {
    boolean enabled();

    PushResult send(String phoneId, SosCall call);
}
