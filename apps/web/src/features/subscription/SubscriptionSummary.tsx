import type { ReactNode } from "react";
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
  /** The main button of the screen. */
  children?: ReactNode;
}

export function SubscriptionSummary({ subscription, usedVehicles, children }: SubscriptionSummaryProps) {
  const planSlug = planSlugFor(subscription.plan ?? "PERSONAL");
  const plan = PLANS[planSlug];
  const phone = subscription.phoneVehicles ?? 0;
  const gps = subscription.gpsVehicles ?? 0;
  const monthly = totals(planSlug, gps, phone).monthly;
  const status = subscription.status ? STATUS[subscription.status] : "Unknown";
  const color = { ACTIVE: "arrived", CANCELED: "ended" }[subscription.status as string] ?? "pending";
  return (
    <section className="fp-plan" aria-label="Current subscription">
      <h2>
        {plan.name} <span className={`fp-tag fp-tag--${color}`}>{status}</span>
      </h2>
      <p className="fp-plan__price">
        <strong>{money(monthly)}</strong> / month
      </p>
      <div className="fp-plan__used">
        <p>
          <strong>{usedVehicles}</strong> of {phone + gps} vehicles in use
        </p>
        <progress aria-label="Vehicles in use" max={phone + gps || 1} value={usedVehicles} />
        <small>
          {gps} GPS · {phone} {phone === 1 ? "phone" : "phones"} as GPS
        </small>
      </div>
      <small>
        Up to {subscription.maxVehicles ?? plan.max} vehicles · {subscription.historyDays ?? 0} days of history · USD without IVA
      </small>
      {children}
    </section>
  );
}
