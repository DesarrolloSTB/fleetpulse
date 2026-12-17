package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetMeUseCaseTest {

    @Test
    void returnsProfileWhenPresent() {
        UserProfile profile = new UserProfile(
                UUID.randomUUID(), UUID.randomUUID(), "Bruno", "ACCOUNT_ADMIN",
                Plan.BUSINESS, AccountStatus.ACTIVE, true);
        GetMeUseCase useCase = new GetMeUseCase(subject -> "admin-sub".equals(subject)
                ? Optional.of(profile)
                : Optional.empty());

        assertThat(useCase.execute("admin-sub")).contains(profile);
        assertThat(useCase.execute("missing")).isEmpty();
    }
}
