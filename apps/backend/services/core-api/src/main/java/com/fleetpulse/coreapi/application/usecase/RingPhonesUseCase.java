package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PushPort;
import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import com.fleetpulse.coreapi.domain.sos.PushResult;
import com.fleetpulse.coreapi.domain.alert.PhoneAlert;

/** Rings the phones of the admins and of the owners with an alert, and clears them when it closes (FTW-120, FTW-354). */
public class RingPhonesUseCase {
    private final SosPhonePort phones;
    private final PushPort push;

    public RingPhonesUseCase(SosPhonePort phones, PushPort push) {
        this.phones = phones;
        this.push = push;
    }

    /** How many alerts all their phones know. The others wait for the next time. */
    public int execute(int limit) {
        if (!push.enabled()) return 0;
        int done = 0;
        for (PhoneAlert alert : phones.findPending(limit)) {
            if (sendToAll(alert)) {
                phones.markSent(alert);
                done++;
            }
        }
        return done;
    }

    private boolean sendToAll(PhoneAlert alert) {
        boolean all = true;
        for (String phone : alert.phones()) {
            PushResult result = push.send(phone, alert);
            if (result == PushResult.GONE) phones.forget(phone);
            if (result == PushResult.FAILED) all = false;
        }
        return all;
    }
}
