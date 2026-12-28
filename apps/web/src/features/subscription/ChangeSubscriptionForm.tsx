import { useState, type FormEvent } from "react";
import { Button } from "@fleetpulse/ui";
import type { Subscription } from "../../model/subscription";
import { useTexts } from "../shared/language";
import { GPS_INSTALL, money, PLANS, planSlugFor, totals, type PlanSlug } from "../signup/plans";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { SUBSCRIPTION_TEXTS } from "./texts";
import { useUpdateSubscription } from "./useSubscription";

export interface ChangeSubscriptionFormProps {
  accessToken: string;
  subscription: Subscription;
}

const PLAN_SLUGS = Object.keys(PLANS) as PlanSlug[];

export function ChangeSubscriptionForm({ accessToken, subscription }: ChangeSubscriptionFormProps) {
  const t = useTexts(SUBSCRIPTION_TEXTS);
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
    <form className="fp-signup__card" aria-label={t.changeTitle} onSubmit={submit}>
      <h2>{t.changeTitle}</h2>
      <label>
        {t.plan}
        <select
          className="fp-input"
          aria-label={t.plan}
          value={plan}
          onChange={(event) => setEdited({ ...edited, plan: event.target.value as PlanSlug })}
        >
          {PLAN_SLUGS.map((slug) => (
            <option key={slug} value={slug}>{PLANS[slug].name}</option>
          ))}
        </select>
        <small>{t.upTo(PLANS[plan].max)}</small>
      </label>
      <div className="fp-signup__options">
        <label>
          {t.phoneVehicles}
          <small>{t.phonePrice(money(PLANS[plan].phone))}</small>
          <input
            type="number"
            min={0}
            aria-label={t.phoneVehicles}
            value={phone}
            onChange={(event) => setEdited({ ...edited, phone: Number(event.target.value) })}
          />
        </label>
        <label>
          {t.gpsVehicles}
          <small>{t.gpsPrice(money(PLANS[plan].gps), money(GPS_INSTALL))}</small>
          <input
            type="number"
            min={0}
            aria-label={t.gpsVehicles}
            value={gps}
            onChange={(event) => setEdited({ ...edited, gps: Number(event.target.value) })}
          />
        </label>
      </div>
      <dl className="fp-signup__lines">
        <div className="fp-signup__total">
          <dt>{t.newPrice}</dt>
          <dd>{money(monthly)} {t.perMonth}</dd>
        </div>
      </dl>
      <p className="fp-signup__note">{t.paidNow}</p>
      {update.isError && (
        <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(update.error, t)}</p>
      )}
      {update.isSuccess && <p role="status">{t.updated}</p>}
      <div className="fp-signup__actions">
        <Button type="submit" disabled={update.isPending || phone + gps < 1}>{t.update}</Button>
      </div>
    </form>
  );
}
