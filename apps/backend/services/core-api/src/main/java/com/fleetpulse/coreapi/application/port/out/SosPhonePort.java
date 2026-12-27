package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.sos.SosCall;
import java.util.List;

/** The phones that ring with an SOS (FTW-120). */
public interface SosPhonePort {
    void register(String subject, String phoneId);

    void forget(String phoneId);

    /** SOS that did not ring yet, and SOS that rang and somebody attended. */
    List<SosCall> findPending(int limit);

    void markSent(SosCall call);
}
