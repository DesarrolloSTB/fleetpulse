package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.Optional;

/** Loads the authenticated user's profile and account state by Keycloak subject ({@code sub}). */
public interface UserProfilePort {
    Optional<UserProfile> findBySubject(String subject);
}
