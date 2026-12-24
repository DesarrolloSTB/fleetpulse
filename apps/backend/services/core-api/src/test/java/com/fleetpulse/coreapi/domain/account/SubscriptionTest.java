package com.fleetpulse.coreapi.domain.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FTW-77: prices (BigDecimal) and subscription state transitions (US-01, US-18). */
class SubscriptionTest {

    private static final Instant DAY_0 = Instant.parse("2026-12-01T00:00:00Z");
    private static final UUID ACCOUNT = UUID.randomUUID();

    private static Subscription subscription(Plan plan, AccountStatus status, Instant graceUntil,
                                            int phone, int gps) {
        return new Subscription(ACCOUNT, plan, status, graceUntil, phone, gps, null, null, null);
    }

    @Test
    void tenGpsInFleetCost1010FirstMonthThen120() {
        assertThat(Plan.FLEET.firstMonthPrice(0, 10)).isEqualByComparingTo("1010");
        assertThat(Plan.FLEET.monthlyPrice(0, 10)).isEqualByComparingTo("120");
    }

    @Test
    void eightGpsAndTwoPhoneInFleetCost824FirstMonthThen112() {
        assertThat(Plan.FLEET.firstMonthPrice(2, 8)).isEqualByComparingTo("824");
        assertThat(Plan.FLEET.monthlyPrice(2, 8)).isEqualByComparingTo("112");
    }

    @Test
    void pricesUsePhoneAndGpsRatesOfEachPlanAndNeverDouble() {
        assertThat(Plan.PERSONAL.monthlyPrice(2, 1)).isEqualTo(new BigDecimal("16"));
        assertThat(Plan.BUSINESS.monthlyPrice(3, 4)).isEqualTo(new BigDecimal("93"));
        assertThat(Plan.BUSINESS.firstMonthPrice(3, 4)).isEqualTo(new BigDecimal("449"));
        assertThatThrownBy(() -> Plan.FLEET.monthlyPrice(-1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptedPaymentActivatesPendingGraceAndReadOnly() {
        Instant event = DAY_0;

        assertThat(subscription(Plan.FLEET, AccountStatus.PENDING_PAYMENT, null, 2, 8)
                .paymentConfirmed(event).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(subscription(Plan.FLEET, AccountStatus.GRACE, DAY_0.plus(Subscription.GRACE_PERIOD), 2, 8)
                .paymentConfirmed(event).graceUntil()).isNull();
        assertThat(subscription(Plan.FLEET, AccountStatus.READ_ONLY, DAY_0.plusSeconds(60), 2, 8)
                .paymentConfirmed(event).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(subscription(Plan.FLEET, AccountStatus.CANCELED, null, 2, 8)
                .paymentConfirmed(event).status()).isEqualTo(AccountStatus.CANCELED);
    }

    @Test
    void checkoutCompletedStoresPlanCountsAndStripeIds() {
        Subscription paid = subscription(Plan.FLEET, AccountStatus.PENDING_PAYMENT, null, 0, 0)
                .checkoutCompleted(Plan.FLEET, 2, 8, "cus_1", "sub_1", DAY_0);

        assertThat(paid.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(paid.phoneVehicles()).isEqualTo(2);
        assertThat(paid.gpsVehicles()).isEqualTo(8);
        assertThat(paid.stripeCustomerId()).isEqualTo("cus_1");
        assertThat(paid.stripeSubscriptionId()).isEqualTo("sub_1");
        assertThat(paid.lastEventAt()).isEqualTo(DAY_0);
    }

    @Test
    void failedPaymentMovesActiveToGraceForSevenDaysAndKeepsPendingPaymentPending() {
        Instant event = DAY_0;

        Subscription grace = subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8)
                .paymentFailed(event, event);

        assertThat(grace.status()).isEqualTo(AccountStatus.GRACE);
        assertThat(grace.graceUntil()).isEqualTo(event.plus(Subscription.GRACE_PERIOD));
        assertThat(subscription(Plan.FLEET, AccountStatus.PENDING_PAYMENT, null, 2, 8)
                .paymentFailed(event, event).status()).isEqualTo(AccountStatus.PENDING_PAYMENT);
        assertThat(subscription(Plan.FLEET, AccountStatus.GRACE, event, 2, 8)
                .paymentFailed(event, event).status()).isEqualTo(AccountStatus.GRACE);
        assertThat(subscription(Plan.FLEET, AccountStatus.READ_ONLY, event, 2, 8)
                .paymentFailed(event, event).status()).isEqualTo(AccountStatus.READ_ONLY);
    }

    @Test
    void dailyJobMovesGraceToReadOnlyAtDay7ThenCanceledAtDay37() {
        Subscription grace = subscription(Plan.FLEET, AccountStatus.GRACE,
                DAY_0.plus(Subscription.GRACE_PERIOD), 2, 8);

        assertThat(grace.advance(DAY_0.plus(Duration.ofDays(6))).status()).isEqualTo(AccountStatus.GRACE);
        Subscription readOnly = grace.advance(DAY_0.plus(Duration.ofDays(7)));
        assertThat(readOnly.status()).isEqualTo(AccountStatus.READ_ONLY);
        assertThat(readOnly.graceUntil()).isEqualTo(DAY_0.plus(Duration.ofDays(37)));
        assertThat(readOnly.advance(DAY_0.plus(Duration.ofDays(36))).status()).isEqualTo(AccountStatus.READ_ONLY);
        Subscription canceled = readOnly.advance(DAY_0.plus(Duration.ofDays(37)));
        assertThat(canceled.status()).isEqualTo(AccountStatus.CANCELED);
        assertThat(canceled.graceUntil()).isNull();
    }

    @Test
    void lateFailureDoesNotMoveTheAccountBackwardsButALateCheckoutStillApplies() {
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8)
                .paymentConfirmed(DAY_0.plusSeconds(60));

        Subscription lateFailure = active.paymentFailed(DAY_0.plusSeconds(60), DAY_0.plusSeconds(30));
        assertThat(lateFailure).isEqualTo(active);
        // Review 5: a late checkout.session.completed still applies what was paid even when a
        // newer event already changed the status; the event watermark never moves backwards.
        Subscription lateCheckout = active.checkoutCompleted(Plan.PERSONAL, 1, 0, null, null, DAY_0);
        assertThat(lateCheckout.plan()).isEqualTo(Plan.PERSONAL);
        assertThat(lateCheckout.phoneVehicles()).isEqualTo(1);
        assertThat(lateCheckout.gpsVehicles()).isZero();
        assertThat(lateCheckout.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(lateCheckout.lastEventAt()).isEqualTo(DAY_0.plusSeconds(60));
    }

    @Test
    void aLateCheckoutReactivatesAGraceAccountAndCanceledStaysTerminal() {
        Subscription grace = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.GRACE,
                DAY_0.plusSeconds(60), 2, 8, null, null, DAY_0.plusSeconds(60));

        Subscription reactivated = grace.checkoutCompleted(Plan.FLEET, 2, 8, "cus_1", "sub_1", DAY_0);
        assertThat(reactivated.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(reactivated.graceUntil()).isNull();
        assertThat(reactivated.stripeSubscriptionId()).isEqualTo("sub_1");
        assertThat(reactivated.lastEventAt()).isEqualTo(DAY_0.plusSeconds(60));

        Subscription canceled = subscription(Plan.FLEET, AccountStatus.CANCELED, null, 2, 8);
        assertThat(canceled.checkoutCompleted(Plan.FLEET, 2, 8, "cus_1", "sub_1", DAY_0))
                .isEqualTo(canceled);
    }

    @Test
    void payingOnlyADifferenceDoesNotReopenAnOverdueAccount() {
        Subscription grace = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.GRACE,
                DAY_0.plusSeconds(60), 2, 8, "cus_1", "sub_1", null);

        Subscription paid = grace.checkoutCompleted(Plan.FLEET, 3, 8, "cus_1", null, DAY_0);

        assertThat(paid.status()).isEqualTo(AccountStatus.GRACE);
        assertThat(paid.graceUntil()).isEqualTo(DAY_0.plusSeconds(60));
        assertThat(paid.phoneVehicles()).isEqualTo(3);
    }

    @Test
    void deletedSubscriptionIsCanceledEvenWhenTheEventIsLate() {
        Subscription canceled = subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8)
                .subscriptionDeleted(DAY_0);
        assertThat(canceled.status()).isEqualTo(AccountStatus.CANCELED);

        Subscription late = activeAt(DAY_0.plusSeconds(60)).subscriptionDeleted(DAY_0);
        assertThat(late.status()).isEqualTo(AccountStatus.CANCELED);
        assertThat(late.lastEventAt()).isEqualTo(DAY_0.plusSeconds(60));
    }

    @Test
    void differenceToChargesOnlyTheIncrease() {
        Subscription fleet = subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8);

        assertThat(fleet.differenceTo(Plan.BUSINESS, 2, 8)).isEqualByComparingTo("30");
        assertThat(fleet.differenceTo(Plan.FLEET, 2, 10)).isEqualByComparingTo("202");
    }

    @Test
    void differenceIsTheMonthlyIncreasePlusTheOneTimeIncreaseOfGpsDevices() {
        Subscription oneGps = subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 0, 1);

        // Review 2: Fleet with 1 GPS (12+89=101 first month) to 12 phones (96/month) is not free:
        // the monthly increase is charged and the GPS device is never refunded.
        assertThat(oneGps.differenceTo(Plan.FLEET, 12, 0)).isEqualByComparingTo("84");
        assertThat(oneGps.differenceTo(Plan.FLEET, 0, 0)).isEqualByComparingTo("0");
        assertThat(subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8)
                .differenceTo(Plan.FLEET, 2, 6)).isEqualByComparingTo("0");
        assertThat(subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 0)
                .differenceTo(Plan.FLEET, 5, 0)).isEqualByComparingTo("24");
    }

    @Test
    void theFirstPaymentInstallsEveryGpsAndLaterOnesOnlyTheAdded() {
        assertThat(subscription(Plan.FLEET, AccountStatus.PENDING_PAYMENT, null, 2, 8).gpsToInstall(8)).isEqualTo(8);
        Subscription active = subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8);
        assertThat(active.gpsToInstall(10)).isEqualTo(2);
        assertThat(active.gpsToInstall(6)).isZero();
    }

    private static Subscription activeAt(Instant eventAt) {
        return subscription(Plan.FLEET, AccountStatus.ACTIVE, null, 2, 8)
                .paymentConfirmed(eventAt);
    }
}
