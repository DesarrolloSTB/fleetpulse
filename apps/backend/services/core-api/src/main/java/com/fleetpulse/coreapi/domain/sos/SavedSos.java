package com.fleetpulse.coreapi.domain.sos;

/** Outcome of persisting an SOS, distinguishing a new alert from an idempotent replay (FTW-186). */
public record SavedSos(SosAlert alert, boolean created) {
}
