package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import com.fleetpulse.coreapi.support.StubPaymentGateway;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * FTW-77: signed webhook events update the subscription. The decision runs on the state the port
 * provides inside its transaction (review 5), never on a snapshot read before it.
 */
class HandlePaymentEventUseCaseTest {

    private final StubPaymentGateway gateway = new StubPaymentGateway();
    private final SubscriptionPort subscriptions = mock();
    private final HandlePaymentEventUseCase useCase = new HandlePaymentEventUseCase(gateway, subscriptions);
    private final UUID accountId = UUID.randomUUID();
    private final Instant eventAt = Instant.parse("2026-12-03T12:00:00Z");

    @Test
    void confirmedCheckoutActivatesTheAccountWithPlanAndPaidVehicles() {
        Subscription pending = new Subscription(accountId, Plan.FLEET, AccountStatus.PENDING_PAYMENT,
                null, 2, 8, null, null, null);
        AtomicReference<Subscription> applied = new AtomicReference<>();
        when(subscriptions.applyEvent(any(), any())).thenAnswer(invocation -> {
            applied.set(change(invocation).apply(pending));
            return true;
        });
        gateway.webhookEvent = notification("evt_1", PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED,
                Plan.FLEET, 2, 8, new BigDecimal("824.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();

        ArgumentCaptor<PaymentNotification> event = ArgumentCaptor.forClass(PaymentNotification.class);
        verify(subscriptions).applyEvent(event.capture(), any());
        assertThat(event.getValue().eventId()).isEqualTo("evt_1");
        assertThat(event.getValue().type()).isEqualTo(PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED);
        assertThat(applied.get()).isEqualTo(new Subscription(accountId, Plan.FLEET,
                AccountStatus.ACTIVE, null, 2, 8, "cus_1", "sub_1", eventAt));
        // A sign-up checkout created the subscription itself: its items are already correct.
        assertThat(gateway.subscriptionUpdates).isEmpty();
    }

    @Test
    void aDifferenceCheckoutSyncsTheStripeItemsOfTheExistingSubscription() {
        Subscription active = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.applyEvent(any(), any())).thenAnswer(invocation -> {
            change(invocation).apply(active);
            return true;
        });
        // A one-time difference checkout carries no subscription id (review 1).
        gateway.webhookEvent = new PaymentNotification("evt_diff",
                PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED, eventAt, accountId,
                "cus_1", null, Plan.BUSINESS, 2, 8, new BigDecimal("30.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();

        assertThat(gateway.subscriptionUpdates).containsExactly(
                new StubPaymentGateway.ItemsUpdate("sub_1", Plan.BUSINESS, 2, 8));
    }

    @Test
    void aLateCheckoutStillAppliesWhatWasPaidAfterANewerEvent() {
        // Review 5: a newer event already moved the account (a failed invoice left it in GRACE);
        // the late checkout.session.completed still applies the paid plan, counts and ids, and the
        // event watermark never moves backwards.
        Subscription grace = new Subscription(accountId, Plan.FLEET, AccountStatus.GRACE,
                eventAt.plusSeconds(60), 2, 8, "cus_1", "sub_1", eventAt.plusSeconds(60));
        AtomicReference<Subscription> applied = new AtomicReference<>();
        when(subscriptions.applyEvent(any(), any())).thenAnswer(invocation -> {
            applied.set(change(invocation).apply(grace));
            return true;
        });
        gateway.webhookEvent = notification("evt_late", PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED,
                Plan.BUSINESS, 3, 9, new BigDecimal("449.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();

        assertThat(applied.get()).isEqualTo(new Subscription(accountId, Plan.BUSINESS,
                AccountStatus.ACTIVE, null, 3, 9, "cus_1", "sub_1", eventAt.plusSeconds(60)));
        assertThat(gateway.subscriptionUpdates).containsExactly(
                new StubPaymentGateway.ItemsUpdate("sub_1", Plan.BUSINESS, 3, 9));
    }

    @Test
    void failedInvoiceEntersGraceForSevenDaysAndPaidInvoiceReturnsActive() {
        Subscription active = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_1", null);
        AtomicReference<Subscription> state = new AtomicReference<>(active);
        when(subscriptions.applyEvent(any(), any())).thenAnswer(invocation -> {
            state.set(change(invocation).apply(state.get()));
            return true;
        });
        gateway.webhookEvent = notification("evt_fail", PaymentNotification.Type.INVOICE_PAYMENT_FAILED,
                null, null, null, new BigDecimal("112.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();
        assertThat(state.get().status()).isEqualTo(AccountStatus.GRACE);
        assertThat(state.get().graceUntil()).isEqualTo(eventAt.plus(Subscription.GRACE_PERIOD));

        gateway.webhookEvent = notification("evt_paid", PaymentNotification.Type.INVOICE_PAID,
                null, null, null, new BigDecimal("112.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();
        assertThat(state.get().status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(state.get().graceUntil()).isNull();
    }

    @Test
    void deletedSubscriptionCancelsAndRepeatedEventReturnsFalse() {
        Subscription active = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_1", null);
        AtomicReference<Subscription> applied = new AtomicReference<>();
        when(subscriptions.applyEvent(any(), any())).thenAnswer(invocation -> {
            applied.set(change(invocation).apply(active));
            return true;
        }).thenReturn(false);
        gateway.webhookEvent = new PaymentNotification("evt_del",
                PaymentNotification.Type.CUSTOMER_SUBSCRIPTION_DELETED, eventAt, accountId,
                "cus_1", "sub_1", null, null, null, BigDecimal.ZERO, "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();
        assertThat(useCase.handle("{}", "sig")).isFalse();

        assertThat(applied.get().status()).isEqualTo(AccountStatus.CANCELED);
    }

    @Test
    void anEventOfAnotherSubscriptionOfTheCustomerChangesNothing() {
        Subscription active = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_current", null);
        AtomicReference<Subscription> applied = new AtomicReference<>();
        when(subscriptions.applyEvent(any(), any())).thenAnswer(invocation -> {
            applied.set(change(invocation).apply(active));
            return true;
        });
        gateway.webhookEvent = notification("evt_old", PaymentNotification.Type.CUSTOMER_SUBSCRIPTION_DELETED,
                null, null, null, BigDecimal.ZERO, "USD");

        useCase.handle("{}", "sig");

        assertThat(applied.get()).isEqualTo(active);
    }

    @Test
    void checkoutWithoutPlanOrCountsIsRejectedAndChangesNothing() {
        gateway.webhookEvent = notification("evt_bad", PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED,
                null, null, null, new BigDecimal("824.00"), "USD");

        assertThatThrownBy(() -> useCase.handle("{}", "sig"))
                .isInstanceOfSatisfying(PaymentWebhookRejected.class,
                        rejected -> assertThat(rejected.reason())
                                .isEqualTo(PaymentWebhookRejected.Reason.INVALID_EVENT));
        verify(subscriptions, never()).applyEvent(any(), any());
    }

    @Test
    void unknownAccountReturnsFalseWithoutSaving() {
        when(subscriptions.applyEvent(any(), any())).thenReturn(false);
        gateway.webhookEvent = notification("evt_unknown", PaymentNotification.Type.INVOICE_PAID,
                null, null, null, new BigDecimal("112.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isFalse();
    }

    @Test
    void anIgnoredEventTypeChangesNothing() {
        // Review 6: the gateway maps an unused event type to an empty notification; the webhook
        // answers 204 and no account change is asked for.
        PaymentGateway ignored = mock(PaymentGateway.class);
        when(ignored.verifyWebhook("{}", "sig")).thenReturn(Optional.empty());
        HandlePaymentEventUseCase ignoredUseCase = new HandlePaymentEventUseCase(ignored, subscriptions);

        assertThat(ignoredUseCase.handle("{}", "sig")).isFalse();
        verify(subscriptions, never()).applyEvent(any(), any());
    }

    private static Function<Subscription, Subscription> change(
            org.mockito.invocation.InvocationOnMock invocation) {
        return invocation.getArgument(1);
    }

    private PaymentNotification notification(String id, PaymentNotification.Type type,
            Plan plan, Integer phone, Integer gps, BigDecimal amount, String currency) {
        return new PaymentNotification(id, type, eventAt, accountId, "cus_1", "sub_1",
                plan, phone, gps, amount, currency);
    }
}