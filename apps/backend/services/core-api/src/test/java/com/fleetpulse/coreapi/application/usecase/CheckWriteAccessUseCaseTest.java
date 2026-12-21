package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FTW-116: the account status decides if its users may write; the port is a lambda. */
class CheckWriteAccessUseCaseTest {

    @Test
    void activeAndGraceAccountsMayWrite() {
        assertThat(useCaseFor(AccountStatus.ACTIVE).canWrite("admin")).isTrue();
        assertThat(useCaseFor(AccountStatus.GRACE).canWrite("admin")).isTrue();
    }

    @Test
    void readOnlyAndCanceledAccountsMayNotWrite() {
        assertThat(useCaseFor(AccountStatus.READ_ONLY).canWrite("admin")).isFalse();
        assertThat(useCaseFor(AccountStatus.CANCELED).canWrite("admin")).isFalse();
    }

    @Test
    void userWithoutProfileIsLeftToTheEndpoint() {
        assertThat(new CheckWriteAccessUseCase(subject -> Optional.empty()).canWrite("nobody")).isTrue();
    }

    private static CheckWriteAccessUseCase useCaseFor(AccountStatus status) {
        Account account = new Account(UUID.randomUUID(), Plan.FLEET, status, 10, 0);
        return new CheckWriteAccessUseCase(subject -> Optional.of(account));
    }
}
