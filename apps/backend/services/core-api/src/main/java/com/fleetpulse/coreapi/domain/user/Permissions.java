package com.fleetpulse.coreapi.domain.user;

/**
 * What the admin lets a driver or a vehicle owner do (FTW-345). The role says what they see, and that does not change.
 * An owner who also drives has the two things of a person in the vehicle: the phone as GPS and the SOS button.
 */
public record Permissions(boolean sharePrivate, boolean shareCustomer, boolean changeTrips, boolean alsoDrives) {
}
