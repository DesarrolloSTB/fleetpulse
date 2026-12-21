package com.fleetpulse.coreapi.domain.sos;

/** Outcome of persisting an SOS, including delivery flags for idempotent retries (FTW-186). */
public record SavedSos(SosAlert alert, boolean created, boolean published, boolean contactNotified) {
    public SavedSos(SosAlert alert, boolean created) {
        this(alert, created, false, false);
    }
}
