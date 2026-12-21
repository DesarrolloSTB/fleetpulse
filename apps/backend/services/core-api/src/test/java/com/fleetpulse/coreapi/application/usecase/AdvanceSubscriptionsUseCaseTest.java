package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** FTW-77: daily job moves GRACE to READ_ONLY on day 7 and READ_ONLY to CANCELED on day 37. */
class AdvanceSubscriptionsUseCaseTest {
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-20T03:30:00Z");

    private final SubscriptionPort subscriptions = mock();
    private final AdvanceSubscriptionsUseCase useCase = new AdvanceSubscriptionsUseCase(
            subscriptions, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void expiredGraceMovesToReadOnlyAndExpiredReadOnlyMovesToCanceled() {
        Instant graceDeadline = NOW.minusSeconds(1);
        Subscription grace = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.GRACE,
                graceDeadline, 2, 8, "cus_1", "sub_1", null);
        Subscription readOnly = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.READ_ONLY,
                NOW, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(grace, readOnly));

        assertThat(useCase.advanceDue()).isEqualTo(2);

        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptions, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).containsExactly(
                new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.READ_ONLY,
                        graceDeadline.plus(Subscription.READ_ONLY_PERIOD), 2, 8, "cus_1", "sub_1", null),
                new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.CANCELED,
                        null, 2, 8, "cus_1", "sub_1", null));
    }

    @Test
    void graceUntilKeepsDayThirtySevenEvenWhenTheJobRunsLate() {
        Instant graceDeadline = NOW.minusSeconds(3 * 24 * 3600L);
        Subscription grace = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.GRACE,
                graceDeadline, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(grace));

        assertThat(useCase.advanceDue()).isEqualTo(1);

        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptions).save(saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(AccountStatus.READ_ONLY);
        assertThat(saved.getValue().graceUntil())
                .isEqualTo(graceDeadline.plus(Subscription.READ_ONLY_PERIOD));
    }

    @Test
    void notYetDueSubscriptionsAreNotSaved() {
        Subscription future = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.GRACE,
                NOW.plusSeconds(1), 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(future));

        assertThat(useCase.advanceDue()).isZero();
        verify(subscriptions, never()).save(any());
    }
}
