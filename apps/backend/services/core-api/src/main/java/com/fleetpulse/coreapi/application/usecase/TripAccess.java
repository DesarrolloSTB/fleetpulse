package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;

/** Shared profile, role, plan and read-only checks for customers, routes, trips and zones. */
public class TripAccess {
    private final UserProfilePort profiles;

    public TripAccess(UserProfilePort profiles) {
        this.profiles = profiles;
    }

    public UserProfile requireAdmin(String subject) {
        return require(subject, false);
    }

    public UserProfile requireAdminWrite(String subject) {
        return writable(requireAdmin(subject));
    }

    /** Zones are in every plan, also in Personal (FTW-376). */
    public UserProfile requireAdminOfAnyPlan(String subject) {
        return requireRole(subject, false);
    }

    public UserProfile requireAdminOfAnyPlanWrite(String subject) {
        return writable(requireAdminOfAnyPlan(subject));
    }

    /** The admin, or a driver when the admin lets them create and change trips (FTW-334, FTW-343). */
    public UserProfile requirePlanner(String subject) {
        return require(subject, true);
    }

    public UserProfile requirePlannerWrite(String subject) {
        return writable(requirePlanner(subject));
    }

    private UserProfile require(String subject, boolean drivers) {
        UserProfile profile = requireRole(subject, drivers);
        if (profile.plan() != Plan.FLEET && profile.plan() != Plan.BUSINESS) {
            throw new TripRejected(TripRejected.Reason.PLAN_NOT_ALLOWED);
        }
        return profile;
    }

    private UserProfile requireRole(String subject, boolean drivers) {
        UserProfile profile = profiles.findBySubject(subject)
                .orElseThrow(() -> new TripRejected(TripRejected.Reason.NO_ACCOUNT));
        boolean allowedDriver = drivers && "DRIVER".equals(profile.role()) && profile.permissions().changeTrips();
        if (!"ACCOUNT_ADMIN".equals(profile.role()) && !allowedDriver) {
            throw new TripRejected(TripRejected.Reason.ROLE_NOT_ALLOWED);
        }
        return profile;
    }

    private static UserProfile writable(UserProfile profile) {
        if (!profile.accountStatus().allowsWrites()) {
            throw new TripRejected(TripRejected.Reason.ACCOUNT_READ_ONLY);
        }
        return profile;
    }
}
