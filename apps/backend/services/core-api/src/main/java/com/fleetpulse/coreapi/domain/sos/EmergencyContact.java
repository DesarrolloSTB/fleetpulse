package com.fleetpulse.coreapi.domain.sos;

/** Emergency contact for a Personal account, notified when an SOS is raised (FTW-186). */
public record EmergencyContact(String name, String phone, String email) {
}
