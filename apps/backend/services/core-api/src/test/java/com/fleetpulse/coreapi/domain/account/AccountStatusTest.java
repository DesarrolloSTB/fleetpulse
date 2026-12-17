package com.fleetpulse.coreapi.domain.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** FTW-116: grace still writes; read-only and canceled accounts do not (US-18 #4). */
class AccountStatusTest {

    @Test
    void activeAndGraceAccountsMayWrite() {
        assertThat(AccountStatus.ACTIVE.allowsWrites()).isTrue();
        assertThat(AccountStatus.GRACE.allowsWrites()).isTrue();
    }

    @Test
    void pendingPaymentReadOnlyAndCanceledAccountsMayNotWrite() {
        assertThat(AccountStatus.PENDING_PAYMENT.allowsWrites()).isFalse();
        assertThat(AccountStatus.READ_ONLY.allowsWrites()).isFalse();
        assertThat(AccountStatus.CANCELED.allowsWrites()).isFalse();
    }
}
