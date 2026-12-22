package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.CANCELED;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.INVALID_VEHICLE_COUNT;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.NO_ACCOUNT;
import static com.fleetpulse.coreapi.application.usecase.SubscriptionRejected.Reason.PLAN_LIMIT_REACHED;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.math.BigDecimal;
import java.util.Map;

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
    private final RequireMainAdminUseCase requireMainAdmin;

    public ManageSubscriptionUseCase(SubscriptionPort subscriptions, StartCheckoutUseCase startCheckout,
                                     PaymentGateway gateway, VehicleRegistryPort registry,
                                     RequireMainAdminUseCase requireMainAdmin) {
        this.subscriptions = subscriptions;
        this.startCheckout = startCheckout;
        this.gateway = gateway;
        this.registry = registry;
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
        if (change.cancel()) {
            if (current.stripeSubscriptionId() != null) {
                gateway.cancelAtPeriodEnd(current.stripeSubscriptionId());
            }
            return new Result(current, null);
        }
        if (current.status() == AccountStatus.PENDING_PAYMENT) {
            String url = startCheckout.forSignup(current.accountId(),
                    subscriptions.findAdminEmail(subject).orElse(null),
                    current.plan(), current.phoneVehicles(), current.gpsVehicles());
            return new Result(current, url);
        }
        if (current.status() == AccountStatus.CANCELED) {
            throw new SubscriptionRejected(CANCELED);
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
        int registered = registry.countByAccount(current.accountId());
        if (total < registered) {
            throw new SubscriptionRejected(PLAN_LIMIT_REACHED, Map.of(
                    "registered", registered,
                    "vehicles", total,
                    "removeFirst", registered - total));
        }
        BigDecimal difference = current.differenceTo(newPlan, newPhone, newGps);
        if (difference.signum() > 0) {
            // Review 4: an account from before Stripe has no subscription to differ against; it
            // starts a subscription checkout, not a one-time payment.
            String url = current.stripeSubscriptionId() != null
                    ? startCheckout.forChange(current.accountId(), current.stripeCustomerId(),
                            newPlan, newPhone, newGps, difference)
                    : startCheckout.forSubscription(current.accountId(), current.stripeCustomerId(),
                            subscriptions.findAdminEmail(subject).orElse(null), newPlan, newPhone, newGps);
            return new Result(current, url);
        }
        // Review 1: a downgrade or a free change only touches our database, so the Stripe items
        // are updated first: if either call fails nothing is saved and the admin can retry.
        if (current.stripeSubscriptionId() != null) {
            gateway.updateSubscriptionItems(current.stripeSubscriptionId(), newPlan, newPhone, newGps);
        }
        Subscription updated = new Subscription(current.accountId(), newPlan, current.status(),
                current.graceUntil(), newPhone, newGps, current.stripeCustomerId(),
                current.stripeSubscriptionId(), current.lastEventAt());
        subscriptions.save(updated);
        return new Result(updated, null);
    }
}
