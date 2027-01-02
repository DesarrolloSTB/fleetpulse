package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.alert.PhoneAlert;
import java.util.List;

/** The phones that ring with an SOS (FTW-120), or when somebody can be taking the vehicle (FTW-354). */
public interface SosPhonePort {
    void register(String subject, String phoneId);

    void forget(String phoneId);

    /** Alerts that did not ring yet, and alerts that rang and are closed now. */
    List<PhoneAlert> findPending(int limit);

    void markSent(PhoneAlert alert);
}
