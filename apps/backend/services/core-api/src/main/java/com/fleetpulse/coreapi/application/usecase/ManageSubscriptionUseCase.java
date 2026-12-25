package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.CANCELED;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.INVALID_VEHICLE_COUNT;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.NO_ACCOUNT;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.NO_SUBSCRIPTION;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.PAYMENT_IN_PROGRESS;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.PLAN_LIMIT_REACHED;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.REMOVE_USERS_FIRST;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.application.port.out.UserDirectoryPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Reads and changes the subscription of the account of the admin (FTW-77, US-18). A higher plan or
 * more paid vehicles pay the difference at checkout; a lower plan or fewer vehicles apply at once.
 * Only the main account admin may use it (FTW-201): a second admin gets 403.
 */
public class ManageSubscriptionUseCase {
    private final SubscriptionPort subscriptions;
    private final StartCheckoutUseCase startCheckout;
    private final PaymentGateway gateway;
    private final VehicleRegistryPort registry;
    private final UserDirectoryPort users;
    private final RequireMainAdminUseCase requireMainAdmin;

    public ManageSubscriptionUseCase(SubscriptionPort subscriptions, StartCheckoutUseCase startCheckout,
                                     PaymentGateway gateway, VehicleRegistryPort registry,
                                     UserDirectoryPort users,
                                     RequireMainAdminUseCase requireMainAdmin) {
        this.subscriptions = subscriptions;
        this.startCheckout = startCheckout;
        this.gateway = gateway;
        this.registry = registry;
        this.users = users;
        this.requireMainAdmin = requireMainAdmin;
    }

    public record Change(Plan plan, Integer phoneVehicles, Integer gpsVehicles, boolean cancel) {
    }

    public record Result(Subscription subscription, String checkoutUrl) {
    }

    public Subscription get(String subject) {
        requireMainAdmin.require(subject);
        return subscriptions.findBySubject(subject)
                .orElseThrow(() -> new SubscriptionRejected(NO_ACCOUNT));
    }

    public Result update(String subject, Change change) {
        Subscription current = get(subject);
        if (current.status() == AccountStatus.CANCELED) {
            throw new SubscriptionRejected(CANCELED);
        }
        if (change.cancel()) {
            if (current.stripeSubscriptionId() == null) {
                throw new SubscriptionRejected(NO_SUBSCRIPTION);
            }
            gateway.cancelAtPeriodEnd(current.stripeSubscriptionId());
            return new Result(current, null);
        }
        if (current.status() == AccountStatus.PENDING_PAYMENT) {
            String url = startCheckout.forSignup(current.accountId(),
                    subscriptions.findAdminEmail(subject).orElse(null),
                    current.plan(), current.phoneVehicles(), current.gpsVehicles());
            return new Result(current, url);
        }
        // The monthly payment failed: that invoice is paid, or the card changed, in the Stripe portal.
        // Paying only the difference of an upgrade must not reopen the account.
        if (current.stripeCustomerId() != null
                && (current.status() == AccountStatus.GRACE || current.status() == AccountStatus.READ_ONLY)) {
            return new Result(current, gateway.createPortalLink(current.stripeCustomerId()));
        }
        Plan newPlan = change.plan() != null ? change.plan() : current.plan();
        int newPhone = change.phoneVehicles() != null ? change.phoneVehicles() : current.phoneVehicles();
        int newGps = change.gpsVehicles() != null ? change.gpsVehicles() : current.gpsVehicles();
        if (newPhone < 0 || newGps < 0 || newPhone + newGps < 1) {
            throw new SubscriptionRejected(INVALID_VEHICLE_COUNT);
        }
        int total = newPhone + newGps;
        if (!newPlan.allowsVehicleCount(total)) {
            throw new SubscriptionRejected(PLAN_LIMIT_REACHED, Map.of(
                    "maxVehicles", newPlan.maxVehicles().getAsInt(),
                    "vehicles", total,
                    "removeFirst", total - newPlan.maxVehicles().getAsInt()));
        }
        // Review 3: the paid counts must also cover the REGISTERED vehicles, or the account keeps
        // vehicles nobody pays for.
        requireRegisteredVehiclesFit(current.accountId(), total, newGps);
        // The plan would hide the user screens, so these users would keep an access nobody can remove.
        int otherUsers = newPlan.allowsUserManagement() ? 0 : users.list(current.accountId()).size() - 1;
        if (otherUsers > 0) {
            throw new SubscriptionRejected(REMOVE_USERS_FIRST, Map.of("removeFirst", otherUsers));
        }
        BigDecimal difference = current.differenceTo(newPlan, newPhone, newGps);
        if (difference.signum() > 0) {
            // Review 4: an account from before Stripe has no subscription to differ against; it
            // starts a subscription checkout, not a one-time payment.
            String url = current.stripeSubscriptionId() != null
                    ? startCheckout.forChange(current.accountId(), current.stripeCustomerId(),
                            newPlan, newPhone, newGps, difference)
                    : startCheckout.forSubscription(current.accountId(), current.stripeCustomerId(),
                            subscriptions.findAdminEmail(subject).orElse(null), newPlan, newPhone, newGps,
                            Math.max(0, newGps - current.gpsVehicles()));
            return new Result(current, url);
        }
        Subscription updated = new Subscription(current.accountId(), newPlan, current.status(),
                current.graceUntil(), newPhone, newGps, current.stripeCustomerId(),
                current.stripeSubscriptionId(), current.lastEventAt());
        if (!updated.equals(current)) {
            startCheckout.expireOpen(current.accountId());
        }
        // Stripe is updated before the row is saved, on the locked row: if Stripe fails nothing is
        // saved, and a payment event that arrived in the meantime is not overwritten.
        subscriptions.applyLockedChange(current.accountId(), latest -> {
            if (!latest.equals(current)) {
                throw new SubscriptionRejected(PAYMENT_IN_PROGRESS);
            }
            // Registering a vehicle does not change the account row, so latest.equals(current)
            // misses a vehicle added before this lock was acquired (FTW-234).
            requireRegisteredVehiclesFit(current.accountId(), total, newGps);
            if (current.stripeSubscriptionId() != null) {
                gateway.updateSubscriptionItems(current.stripeSubscriptionId(), newPlan, newPhone, newGps);
            }
            return updated;
        });
        return new Result(updated, null);
    }

    private void requireRegisteredVehiclesFit(UUID accountId, int total, int gpsVehicles) {
        int registered = registry.countByAccount(accountId);
        if (total < registered) {
            throw new SubscriptionRejected(PLAN_LIMIT_REACHED, Map.of(
                    "registered", registered,
                    "vehicles", total,
                    "removeFirst", registered - total));
        }
        int registeredGps = registry.countGpsByAccount(accountId, null);
        if (gpsVehicles < registeredGps) {
            throw new SubscriptionRejected(PLAN_LIMIT_REACHED, Map.of(
                    "registeredGps", registeredGps,
                    "gpsVehicles", gpsVehicles,
                    "removeFirst", registeredGps - gpsVehicles));
        }
    }
}
