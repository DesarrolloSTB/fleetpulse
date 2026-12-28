package com.fleetpulse.coreapi.domain.sos;

public enum PushResult {
    SENT,
    /** The app is not on that phone any more. */
    GONE,
    FAILED
}
