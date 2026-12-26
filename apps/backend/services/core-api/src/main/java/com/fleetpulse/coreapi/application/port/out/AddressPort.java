package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.place.Address;

/** Turns a position into a street and a near place (FTW-306). */
public interface AddressPort {
    /** Never fails: without an answer it is {@link Address#UNKNOWN}. It can take some seconds. */
    Address find(double lat, double lon);
}
