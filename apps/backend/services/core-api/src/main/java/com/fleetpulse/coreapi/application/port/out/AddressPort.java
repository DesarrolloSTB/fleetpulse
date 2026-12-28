package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.place.Address;
import com.fleetpulse.coreapi.domain.place.FoundPlace;
import java.util.List;

/** Turns a position into a street and a near place (FTW-306). */
public interface AddressPort {
    /** Never fails: without an answer it is {@link Address#UNKNOWN}. It can take some seconds. */
    Address find(double lat, double lon);

    /** The places with a name like this text (FTW-342). It never fails either: without an answer it is empty. */
    List<FoundPlace> search(String text);
}
