package com.fleetpulse.coreapi.domain.account;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Subscription state of an account (FTW-77, US-01, US-18): plan, status, paid vehicle counts and
 * Stripe ids. Pure Java; persistence and Stripe live in adapters.
 */
public record Subscription(
        UUID accountId,
        Plan plan,
        AccountStatus status,
        Instant graceUntil,
        int phoneVehicles,
        int gpsVehicles,
        String stripeCustomerId,
        String stripeSubscriptionId,
        Instant lastEventAt) {

    public static final Duration GRACE_PERIOD = Duration.ofDays(7);
    public static final Duration READ_ONLY_PERIOD = Duration.ofDays(30);

    /** A checkout is paid: PENDING_PAYMENT, GRACE or READ_ONLY become ACTIVE; CANCELED stays. */
    public Subscription paymentConfirmed(Instant eventAt) {
        if (isStale(eventAt) || status == AccountStatus.CANCELED) {
            return this;
        }
        return with(plan, AccountStatus.ACTIVE, null, phoneVehicles, gpsVehicles,
                stripeCustomerId, stripeSubscriptionId, eventAt);
    }

    /**
     * A checkout session is completed, carrying the plan and paid vehicle counts. A late checkout
     * still applies what was paid even when a newer event already changed the status (FTW-77
     * review 5), but the event watermark never moves backwards and CANCELED stays terminal.
     * Without a {@code subscriptionId} it only paid a difference: the overdue month is still owed, so
     * GRACE and READ_ONLY stay.
     */
    public Subscription checkoutCompleted(
            Plan newPlan, int newPhoneVehicles, int newGpsVehicles,
            String customerId, String subscriptionId, Instant eventAt) {
        if (status == AccountStatus.CANCELED) {
            return this;
        }
        boolean stillOverdue = subscriptionId == null
                && (status == AccountStatus.GRACE || status == AccountStatus.READ_ONLY);
        return with(newPlan, stillOverdue ? status : AccountStatus.ACTIVE, stillOverdue ? graceUntil : null,
                newPhoneVehicles, newGpsVehicles,
                customerId != null ? customerId : stripeCustomerId,
                subscriptionId != null ? subscriptionId : stripeSubscriptionId,
                isStale(eventAt) ? lastEventAt : eventAt);
    }

    /** A monthly payment failed: only an ACTIVE account enters GRACE for 7 days. */
    public Subscription paymentFailed(Instant now, Instant eventAt) {
        if (isStale(eventAt) || status != AccountStatus.ACTIVE) {
            return this;
        }
        return with(plan, AccountStatus.GRACE, now.plus(GRACE_PERIOD), phoneVehicles, gpsVehicles,
                stripeCustomerId, stripeSubscriptionId, eventAt);
    }

    /** Stripe deleted the subscription: terminal CANCELED, even when the event arrives late. */
    public Subscription subscriptionDeleted(Instant eventAt) {
        return with(plan, AccountStatus.CANCELED, null, phoneVehicles, gpsVehicles,
                stripeCustomerId, stripeSubscriptionId, isStale(eventAt) ? lastEventAt : eventAt);
    }

    /**
     * Daily transition: GRACE ends at its date (READ_ONLY for 30 days, until day 37 counted from
     * the start of grace), then CANCELED. Keeps the deadline so a late job still lands on day 37.
     */
    public Subscription advance(Instant now) {
        if (status == AccountStatus.GRACE && graceUntil != null && !graceUntil.isAfter(now)) {
            return with(plan, AccountStatus.READ_ONLY, graceUntil.plus(READ_ONLY_PERIOD),
                    phoneVehicles, gpsVehicles, stripeCustomerId, stripeSubscriptionId, lastEventAt);
        }
        if (status == AccountStatus.READ_ONLY && graceUntil != null && !graceUntil.isAfter(now)) {
            return with(plan, AccountStatus.CANCELED, null, phoneVehicles, gpsVehicles,
                    stripeCustomerId, stripeSubscriptionId, lastEventAt);
        }
        return this;
    }

    /** First month of the paid vehicles includes the GPS device purchase. */
    public java.math.BigDecimal firstMonthPrice() {
        return plan.firstMonthPrice(phoneVehicles, gpsVehicles);
    }

    /** Monthly renewal of the paid vehicles. */
    public java.math.BigDecimal monthlyPrice() {
        return plan.monthlyPrice(phoneVehicles, gpsVehicles);
    }

    /**
     * Difference to pay when moving to another plan or more vehicles (FTW-77 review 2): the
     * increase of the monthly price plus the $89 GPS device for each added GPS vehicle. A lower
     * monthly price or GPS count never refunds: the difference is at least zero.
     */
    public java.math.BigDecimal differenceTo(Plan newPlan, int newPhoneVehicles, int newGpsVehicles) {
        java.math.BigDecimal monthly = newPlan.monthlyPrice(newPhoneVehicles, newGpsVehicles)
                .subtract(plan.monthlyPrice(phoneVehicles, gpsVehicles));
        java.math.BigDecimal devices = Plan.GPS_DEVICE_PRICE.multiply(java.math.BigDecimal.valueOf(
                Math.max(0, newGpsVehicles - gpsVehicles)));
        return monthly.max(java.math.BigDecimal.ZERO).add(devices);
    }

    private boolean isStale(Instant eventAt) {
        return eventAt != null && lastEventAt != null && eventAt.isBefore(lastEventAt);
    }

    private Subscription with(
            Plan newPlan, AccountStatus newStatus, Instant newGraceUntil,
            int newPhoneVehicles, int newGpsVehicles,
            String customerId, String subscriptionId, Instant eventAt) {
        return new Subscription(accountId, newPlan, newStatus, newGraceUntil,
                newPhoneVehicles, newGpsVehicles, customerId, subscriptionId, eventAt);
    }
}
