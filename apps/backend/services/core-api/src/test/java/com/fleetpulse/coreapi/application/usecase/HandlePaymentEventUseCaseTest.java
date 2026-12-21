package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.PaymentRecord;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import com.fleetpulse.coreapi.support.StubPaymentGateway;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** FTW-77: signed webhook events update the subscription and record one payment per event id. */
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
        when(subscriptions.findById(accountId)).thenReturn(Optional.of(pending));
        when(subscriptions.applyEvent(any(), any())).thenReturn(true);
        gateway.webhookEvent = notification("evt_1", PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED,
                Plan.FLEET, 2, 8, new BigDecimal("824.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();

        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        ArgumentCaptor<PaymentRecord> payment = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(subscriptions).applyEvent(payment.capture(), saved.capture());
        assertThat(saved.getValue()).isEqualTo(new Subscription(accountId, Plan.FLEET,
                AccountStatus.ACTIVE, null, 2, 8, "cus_1", "sub_1", eventAt));
        assertThat(payment.getValue()).isEqualTo(new PaymentRecord(accountId, "evt_1",
                new BigDecimal("824.00"), "USD", PaymentRecord.Status.PAID, eventAt));
    }

    @Test
    void failedInvoiceEntersGraceForSevenDaysAndPaidInvoiceReturnsActive() {
        Subscription active = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findByStripeCustomerOrSubscription("cus_1", "sub_1"))
                .thenReturn(Optional.of(active));
        when(subscriptions.applyEvent(any(), any())).thenReturn(true);
        gateway.webhookEvent = notification("evt_fail", PaymentNotification.Type.INVOICE_PAYMENT_FAILED,
                null, null, null, new BigDecimal("112.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();

        ArgumentCaptor<Subscription> failed = ArgumentCaptor.forClass(Subscription.class);
        ArgumentCaptor<PaymentRecord> failedPayment = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(subscriptions).applyEvent(failedPayment.capture(), failed.capture());
        assertThat(failed.getValue().status()).isEqualTo(AccountStatus.GRACE);
        assertThat(failed.getValue().graceUntil()).isEqualTo(eventAt.plus(Subscription.GRACE_PERIOD));
        assertThat(failedPayment.getValue().status()).isEqualTo(PaymentRecord.Status.FAILED);
        assertThat(failedPayment.getValue().paidAt()).isNull();

        Subscription grace = new Subscription(accountId, Plan.FLEET, AccountStatus.GRACE,
                eventAt.plus(Subscription.GRACE_PERIOD), 2, 8, "cus_1", "sub_1", eventAt);
        when(subscriptions.findByStripeCustomerOrSubscription("cus_1", "sub_1"))
                .thenReturn(Optional.of(grace));
        gateway.webhookEvent = notification("evt_paid", PaymentNotification.Type.INVOICE_PAID,
                null, null, null, new BigDecimal("112.00"), "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();

        ArgumentCaptor<Subscription> paid = ArgumentCaptor.forClass(Subscription.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<PaymentRecord> paidPayment = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(subscriptions, org.mockito.Mockito.times(2)).applyEvent(paidPayment.capture(), paid.capture());
        assertThat(paid.getValue().status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(paid.getValue().graceUntil()).isNull();
        assertThat(paidPayment.getValue().status()).isEqualTo(PaymentRecord.Status.PAID);
    }

    @Test
    void deletedSubscriptionCancelsAndRepeatedEventReturnsFalse() {
        Subscription active = new Subscription(accountId, Plan.FLEET, AccountStatus.ACTIVE,
                null, 2, 8, "cus_1", "sub_1", null);
        when(subscriptions.findById(accountId)).thenReturn(Optional.of(active));
        when(subscriptions.applyEvent(any(), any())).thenReturn(true, false);
        gateway.webhookEvent = new PaymentNotification("evt_del",
                PaymentNotification.Type.CUSTOMER_SUBSCRIPTION_DELETED, eventAt, accountId,
                "cus_1", "sub_1", null, null, null, BigDecimal.ZERO, "USD");

        assertThat(useCase.handle("{}", "sig")).isTrue();
        assertThat(useCase.handle("{}", "sig")).isFalse();

        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        ArgumentCaptor<PaymentRecord> payment = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(subscriptions, org.mockito.Mockito.times(2)).applyEvent(payment.capture(), saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(AccountStatus.CANCELED);
        assertThat(payment.getValue().status()).isEqualTo(PaymentRecord.Status.PENDING);
    }

    @Test
    void checkoutWithoutPlanOrCountsIsRejectedAndChangesNothing() {
        Subscription pending = new Subscription(accountId, Plan.FLEET, AccountStatus.PENDING_PAYMENT,
                null, 2, 8, null, null, null);
        when(subscriptions.findById(accountId)).thenReturn(Optional.of(pending));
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
        gateway.webhookEvent = notification("evt_unknown", PaymentNotification.Type.INVOICE_PAID,
                null, null, null, new BigDecimal("112.00"), "USD");
        when(subscriptions.findByStripeCustomerOrSubscription("cus_1", "sub_1"))
                .thenReturn(Optional.empty());

        assertThat(useCase.handle("{}", "sig")).isFalse();
        verify(subscriptions, never()).applyEvent(any(), any());
    }

    private PaymentNotification notification(String id, PaymentNotification.Type type,
            Plan plan, Integer phone, Integer gps, BigDecimal amount, String currency) {
        return new PaymentNotification(id, type, eventAt, accountId, "cus_1", "sub_1",
                plan, phone, gps, amount, currency);
    }
}
