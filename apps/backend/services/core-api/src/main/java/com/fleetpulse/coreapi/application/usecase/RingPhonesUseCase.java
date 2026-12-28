package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PushPort;
import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import com.fleetpulse.coreapi.domain.sos.PushResult;
import com.fleetpulse.coreapi.domain.sos.SosCall;

/** Rings the phones of the admins and of the owner with an SOS, and clears them when it is attended (FTW-120). */
public class RingPhonesUseCase {
    private final SosPhonePort phones;
    private final PushPort push;

    public RingPhonesUseCase(SosPhonePort phones, PushPort push) {
        this.phones = phones;
        this.push = push;
    }

    /** How many SOS all their phones know. The others wait for the next time. */
    public int execute(int limit) {
        if (!push.enabled()) return 0;
        int done = 0;
        for (SosCall call : phones.findPending(limit)) {
            if (sendToAll(call)) {
                phones.markSent(call);
                done++;
            }
        }
        return done;
    }

    private boolean sendToAll(SosCall call) {
        boolean all = true;
        for (String phone : call.phones()) {
            PushResult result = push.send(phone, call);
            if (result == PushResult.GONE) phones.forget(phone);
            if (result == PushResult.FAILED) all = false;
        }
        return all;
    }
}
