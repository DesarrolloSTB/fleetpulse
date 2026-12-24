package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;

/** Shared profile, role, plan and read-only checks for customers, routes and trips. */
public class TripAccess {
    private final UserProfilePort profiles;

    public TripAccess(UserProfilePort profiles) {
        this.profiles = profiles;
    }

    public UserProfile requireAdmin(String subject) {
        UserProfile profile = profiles.findBySubject(subject)
                .orElseThrow(() -> new TripRejected(TripRejected.Reason.NO_ACCOUNT));
        if (!"ACCOUNT_ADMIN".equals(profile.role())) {
            throw new TripRejected(TripRejected.Reason.ROLE_NOT_ALLOWED);
        }
        if (profile.plan() != Plan.FLEET && profile.plan() != Plan.BUSINESS) {
            throw new TripRejected(TripRejected.Reason.PLAN_NOT_ALLOWED);
        }
        return profile;
    }

    public UserProfile requireAdminWrite(String subject) {
        UserProfile profile = requireAdmin(subject);
        if (!profile.accountStatus().allowsWrites()) {
            throw new TripRejected(TripRejected.Reason.ACCOUNT_READ_ONLY);
        }
        return profile;
    }
}
