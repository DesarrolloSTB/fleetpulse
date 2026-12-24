import { useState, type FormEvent } from "react";
import { Button } from "@fleetpulse/ui";
import type { Subscription } from "../../model/subscription";
import { GPS_INSTALL, money, PLANS, planSlugFor, totals, type PlanSlug } from "../signup/plans";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { useUpdateSubscription } from "./useSubscription";

export interface ChangeSubscriptionFormProps {
  accessToken: string;
  subscription: Subscription;
}

const PLAN_SLUGS = Object.keys(PLANS) as PlanSlug[];

export function ChangeSubscriptionForm({ accessToken, subscription }: ChangeSubscriptionFormProps) {
  // Only what the user edits is kept here: the rest follows the subscription when a payment is confirmed.
  const [edited, setEdited] = useState<{ plan?: PlanSlug; phone?: number; gps?: number }>({});
  const {
    plan = planSlugFor(subscription.plan ?? "PERSONAL"),
    phone = subscription.phoneVehicles ?? 0,
    gps = subscription.gpsVehicles ?? 0,
  } = edited;
  const update = useUpdateSubscription(accessToken);
  const monthly = totals(plan, gps, phone).monthly;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    update.mutate({ plan: PLANS[plan].code, phoneVehicles: phone, gpsVehicles: gps });
  }

  return (
    <form className="fp-signup__card" aria-label="Change vehicles or plan" onSubmit={submit}>
      <h2>Change vehicles or plan</h2>
      <label>
        Plan
        <select
          className="fp-input"
          aria-label="Plan"
          value={plan}
          onChange={(event) => setEdited({ ...edited, plan: event.target.value as PlanSlug })}
        >
          {PLAN_SLUGS.map((slug) => (
            <option key={slug} value={slug}>{PLANS[slug].name}</option>
          ))}
        </select>
        <small>Up to {PLANS[plan].max} vehicles.</small>
      </label>
      <div className="fp-signup__options">
        <label>
          Phone vehicles
          <small>{money(PLANS[plan].phone)} per vehicle per month.</small>
          <input
            type="number"
            min={0}
            aria-label="Phone vehicles"
            value={phone}
            onChange={(event) => setEdited({ ...edited, phone: Number(event.target.value) })}
          />
        </label>
        <label>
          GPS vehicles
          <small>{money(PLANS[plan].gps)} per vehicle per month, plus {money(GPS_INSTALL)} per added GPS device.</small>
          <input
            type="number"
            min={0}
            aria-label="GPS vehicles"
            value={gps}
            onChange={(event) => setEdited({ ...edited, gps: Number(event.target.value) })}
          />
        </label>
      </div>
      <dl className="fp-signup__lines">
        <div className="fp-signup__total">
          <dt>New monthly price</dt>
          <dd>{money(monthly)} / month</dd>
        </div>
      </dl>
      <p className="fp-signup__note">Amount paid now: Stripe shows the exact amount at checkout. Prices without IVA.</p>
      {update.isError && (
        <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(update.error)}</p>
      )}
      {update.isSuccess && <p role="status">Subscription updated.</p>}
      <div className="fp-signup__actions">
        <Button type="submit" disabled={update.isPending || phone + gps < 1}>Update subscription</Button>
      </div>
    </form>
  );
}
