package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.Optional;

public class GetMeUseCase {
    private final UserProfilePort profiles;

    public GetMeUseCase(UserProfilePort profiles) {
        this.profiles = profiles;
    }

    public Optional<UserProfile> execute(String subject) {
        return profiles.findBySubject(subject);
    }
}
