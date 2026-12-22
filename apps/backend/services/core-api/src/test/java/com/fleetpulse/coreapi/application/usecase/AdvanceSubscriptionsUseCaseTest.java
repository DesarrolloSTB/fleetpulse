package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import com.fleetpulse.coreapi.support.StubPaymentGateway;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * FTW-77: daily job moves GRACE to READ_ONLY on day 7 and READ_ONLY to CANCELED on day 37. The
 * move runs on the locked latest state (review 5): an account that paid in the meantime is not
 * overwritten. Canceled accounts also lose their Stripe subscription (review 7).
 */
class AdvanceSubscriptionsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-20T03:30:00Z");
    private static final UUID ACCOUNT = UUID.randomUUID();

    private final SubscriptionPort subscriptions = mock();
    private final StubPaymentGateway gateway = new StubPaymentGateway();
    private final AdvanceSubscriptionsUseCase useCase = new AdvanceSubscriptionsUseCase(
            subscriptions, gateway, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void expiredGraceMovesToReadOnlyAndExpiredReadOnlyMovesToCanceled() {
        UUID graceAccount = UUID.randomUUID();
        UUID readOnlyAccount = UUID.randomUUID();
        Instant graceDeadline = NOW.minusSeconds(1);
        Subscription grace = new Subscription(graceAccount, Plan.FLEET, AccountStatus.GRACE,
                graceDeadline, 2, 8, "cus_1", "sub_1", null);
        Subscription readOnly = new Subscription(readOnlyAccount, Plan.FLEET, AccountStatus.READ_ONLY,
                NOW, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(grace, readOnly));
        AtomicReference<Subscription> movedFromGrace = new AtomicReference<>();
        AtomicReference<Subscription> movedFromReadOnly = new AtomicReference<>();
        when(subscriptions.applyLockedChange(eq(graceAccount), any())).thenAnswer(invocation -> {
            movedFromGrace.set(change(invocation).apply(grace));
            return true;
        });
        when(subscriptions.applyLockedChange(eq(readOnlyAccount), any())).thenAnswer(invocation -> {
            movedFromReadOnly.set(change(invocation).apply(readOnly));
            return true;
        });

        assertThat(useCase.advanceDue()).isEqualTo(2);

        assertThat(movedFromGrace.get()).isEqualTo(new Subscription(graceAccount, Plan.FLEET,
                AccountStatus.READ_ONLY, graceDeadline.plus(Subscription.READ_ONLY_PERIOD),
                2, 8, "cus_1", "sub_1", null));
        assertThat(movedFromReadOnly.get()).isEqualTo(new Subscription(readOnlyAccount, Plan.FLEET,
                AccountStatus.CANCELED, null, 2, 8, "cus_1", "sub_1", null));
        // Review 7: only the canceled account loses its Stripe subscription.
        assertThat(gateway.canceledSubscriptions).containsExactly("sub_1");
    }

    @Test
    void graceUntilKeepsDayThirtySevenEvenWhenTheJobRunsLate() {
        Instant graceDeadline = NOW.minusSeconds(3 * 24 * 3600L);
        Subscription grace = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.GRACE,
                graceDeadline, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(grace));
        AtomicReference<Subscription> moved = new AtomicReference<>();
        when(subscriptions.applyLockedChange(eq(ACCOUNT), any())).thenAnswer(invocation -> {
            moved.set(change(invocation).apply(grace));
            return true;
        });

        assertThat(useCase.advanceDue()).isEqualTo(1);

        assertThat(moved.get().status()).isEqualTo(AccountStatus.READ_ONLY);
        assertThat(moved.get().graceUntil())
                .isEqualTo(graceDeadline.plus(Subscription.READ_ONLY_PERIOD));
        assertThat(gateway.canceledSubscriptions).isEmpty();
    }

    @Test
    void anAccountThatPaidInBetweenIsNotOverwritten() {
        // Review 5: the due list was read before a payment event arrived; the locked re-read now
        // shows ACTIVE, advance() does not move it and the job counts nothing.
        Subscription active = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_1", NOW.minusSeconds(60));
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(active));
        when(subscriptions.applyLockedChange(eq(ACCOUNT), any())).thenAnswer(invocation -> {
            change(invocation).apply(active);
            return false; // the locked state did not move
        });

        assertThat(useCase.advanceDue()).isZero();
    }

    @Test
    void aStripeCancelFailureKeepsTheAccountAndRetriesWithoutStoppingTheOthers() {
        // Review 7: an account whose Stripe subscription cannot be canceled is not moved to
        // CANCELED (nobody pays for a canceled account); the rest of the run continues and the
        // failure is reported so the job retries tomorrow.
        gateway.failCancellations = true;
        UUID stuckAccount = UUID.randomUUID();
        Subscription readOnly = new Subscription(stuckAccount, Plan.FLEET, AccountStatus.READ_ONLY,
                NOW, 2, 8, "cus_1", "sub_stuck", null);
        when(subscriptions.findDueForAdvance(NOW)).thenReturn(List.of(readOnly));
        AtomicReference<Subscription> moved = new AtomicReference<>();
        when(subscriptions.applyLockedChange(eq(stuckAccount), any())).thenAnswer(invocation -> {
            // The cancel fails inside the change, so the adapter transaction rolls back and
            // nothing is saved: the mock propagates the failure like the real adapter does.
            moved.set(change(invocation).apply(readOnly));
            return true;
        });

        assertThatThrownBy(useCase::advanceDue)
                .isInstanceOf(PaymentGatewayException.class)
                .hasMessageContaining("cancel");

        assertThat(moved.get()).isNull();
        assertThat(gateway.canceledSubscriptions).isEmpty();
    }

    private static Function<Subscription, Subscription> change(
            org.mockito.invocation.InvocationOnMock invocation) {
        return invocation.getArgument(1);
    }
}