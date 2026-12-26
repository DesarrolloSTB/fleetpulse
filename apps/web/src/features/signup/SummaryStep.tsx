import type { ReactNode } from "react";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { ApiError } from "../../services/apiClient";
import { GPS_INSTALL, money, PLANS, type PlanSlug } from "./plans";

type Plan = (typeof PLANS)[PlanSlug];

interface SummaryStepProps {
  plan: Plan;
  gps: number;
  phone: number;
  price: { firstMonth: number; monthly: number };
  mutation: { isError: boolean; error: unknown; isPending: boolean; mutate: () => void };
  back: ReactNode;
}

export function SummaryStep({ plan, gps, phone, price, mutation, back }: SummaryStepProps) {
  return (
    <section className="fp-signup__card fp-glass" ref={liquidGlass} aria-label="Summary">
      <h1>Order summary</h1>
      <p>Check your order before paying. Prices in USD + IVA.</p>
      <dl className="fp-signup__lines">
        {gps > 0 && (
          <div>
            <dt>
              {plan.name} plan × {gps} with GPS
            </dt>
            <dd>{money(gps * plan.gps)} / month</dd>
          </div>
        )}
        {phone > 0 && (
          <div>
            <dt>
              {plan.name} plan × {phone} with phone
            </dt>
            <dd>{money(phone * plan.phone)} / month</dd>
          </div>
        )}
        {gps > 0 && (
          <div>
            <dt>WanWay GS10G GPS installed × {gps} (one-time)</dt>
            <dd>{money(gps * GPS_INSTALL)}</dd>
          </div>
        )}
        <div className="fp-signup__total">
          <dt>First month</dt>
          <dd>{money(price.firstMonth)}</dd>
        </div>
        <div>
          <dt>Next months</dt>
          <dd>{money(price.monthly)} / month</dd>
        </div>
      </dl>
      {mutation.isError && (
        <p className="fp-panel__error" role="alert">
          {mutation.error instanceof ApiError && mutation.error.status === 429
            ? "Too many attempts. Wait a minute and try again."
            : "Could not create the account. Try again."}
        </p>
      )}
      <div className="fp-signup__actions">
        {back}
        <Button type="button" disabled={mutation.isPending} onClick={() => mutation.mutate()}>
          Continue to payment
        </Button>
      </div>
    </section>
  );
}
