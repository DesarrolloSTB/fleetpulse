import type { ReactNode } from "react";
import type { Subscription } from "../../model/subscription";
import { useTexts } from "../shared/language";
import { money, PLANS, planSlugFor, totals } from "../signup/plans";
import { SUBSCRIPTION_TEXTS } from "./texts";

export interface SubscriptionSummaryProps {
  subscription: Subscription;
  /** Vehicles currently registered in the account (GET /v1/vehicles). */
  usedVehicles: number;
  /** The main button of the screen. */
  children?: ReactNode;
}

export function SubscriptionSummary({ subscription, usedVehicles, children }: SubscriptionSummaryProps) {
  const t = useTexts(SUBSCRIPTION_TEXTS);
  const planSlug = planSlugFor(subscription.plan ?? "PERSONAL");
  const plan = PLANS[planSlug];
  const phone = subscription.phoneVehicles ?? 0;
  const gps = subscription.gpsVehicles ?? 0;
  const monthly = totals(planSlug, gps, phone).monthly;
  const status = subscription.status ? t.states[subscription.status] : t.unknown;
  const color = { ACTIVE: "arrived", CANCELED: "ended" }[subscription.status as string] ?? "pending";
  return (
    <section className="fp-plan" aria-label={t.current}>
      <h2>
        {plan.name} <span className={`fp-tag fp-tag--${color}`}>{status}</span>
      </h2>
      <p className="fp-plan__price">
        <strong>{money(monthly)}</strong> {t.perMonth}
      </p>
      <div className="fp-plan__used">
        <p>
          <strong>{usedVehicles}</strong> {t.ofInUse(phone + gps)}
        </p>
        <progress aria-label={t.inUse} max={phone + gps || 1} value={usedVehicles} />
        <small>{t.devices(gps, phone)}</small>
      </div>
      <small>{t.limits(subscription.maxVehicles ?? plan.max, subscription.historyDays ?? 0)}</small>
      {children}
    </section>
  );
}
