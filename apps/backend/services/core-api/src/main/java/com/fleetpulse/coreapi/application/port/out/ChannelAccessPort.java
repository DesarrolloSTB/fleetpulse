package com.fleetpulse.coreapi.application.port.out;

import java.util.UUID;

/** Who may read the live channels of a whole account (FTW-60, Confluence 4.7). */
public interface ChannelAccessPort {
    boolean isAccountAdmin(String subject, UUID accountId);
}
