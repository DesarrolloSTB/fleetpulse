import type { Subscription } from "../../model/subscription";
import { money, PLANS, planSlugFor, totals } from "../signup/plans";

const STATUS: Record<NonNullable<Subscription["status"]>, string> = {
  PENDING_PAYMENT: "Pending payment",
  ACTIVE: "Active",
  GRACE: "Grace period",
  READ_ONLY: "Read-only",
  CANCELED: "Canceled",
};

export interface SubscriptionSummaryProps {
  subscription: Subscription;
  /** Vehicles currently registered in the account (GET /v1/vehicles). */
  usedVehicles: number;
}

export function SubscriptionSummary({ subscription, usedVehicles }: SubscriptionSummaryProps) {
  const planSlug = planSlugFor(subscription.plan ?? "PERSONAL");
  const plan = PLANS[planSlug];
  const phone = subscription.phoneVehicles ?? 0;
  const gps = subscription.gpsVehicles ?? 0;
  const monthly = totals(planSlug, gps, phone).monthly;
  const status = subscription.status ? STATUS[subscription.status] : "Unknown";
  return (
    <section className="fp-signup__card" aria-label="Current subscription">
      <h2>Current subscription</h2>
      <dl className="fp-signup__lines">
        <div><dt>Plan</dt><dd>{plan.name}</dd></div>
        <div><dt>Status</dt><dd>{status}</dd></div>
        <div><dt>Vehicle limit</dt><dd>{subscription.maxVehicles ?? plan.max} vehicles</dd></div>
        <div><dt>Paid phone vehicles</dt><dd>{phone}</dd></div>
        <div><dt>Paid GPS vehicles</dt><dd>{gps}</dd></div>
        <div><dt>Used vehicles</dt><dd>{usedVehicles}</dd></div>
        <div><dt>History days</dt><dd>{subscription.historyDays ?? 0} days</dd></div>
        <div className="fp-signup__total"><dt>Monthly price</dt><dd>{money(monthly)} / month</dd></div>
      </dl>
      <p className="fp-signup__note">Prices in USD without IVA.</p>
    </section>
  );
}
