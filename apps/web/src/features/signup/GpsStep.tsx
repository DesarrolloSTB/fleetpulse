import type { FormEvent, ReactNode } from "react";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { GPS_INSTALL, money, PLANS, PLANS_URL, type PlanSlug } from "./plans";
import type { Bind } from "./signupForm";

type Plan = (typeof PLANS)[PlanSlug];

interface GpsStepProps {
  plan: Plan;
  bind: Bind;
  gps: number;
  total: number;
  back: ReactNode;
  next: (event: FormEvent) => void;
}

export function GpsStep({ plan, bind, gps, total, back, next }: GpsStepProps) {
  return (
    <form className="fp-signup__card fp-glass" ref={liquidGlass} aria-label="GPS device" onSubmit={next}>
      <h1>How will we track your vehicles?</h1>
      <p>
        Choose it per vehicle. The {plan.name} plan allows up to {plan.max} vehicles.
      </p>
      <div className="fp-signup__options">
        <label className="fp-signup__option">
          Vehicles with the phone
          <small>{money(plan.phone)} per vehicle per month. The Android app sends the location.</small>
          <input type="number" min={0} {...bind("phoneVehicles")} />
        </label>
        <label className="fp-signup__option">
          Vehicles with a GPS
          <small>
            {money(plan.gps)} per vehicle per month, SIM included. {money(GPS_INSTALL)} once for the installed WanWay GS10G, with 1 year of
            warranty. It is yours.
          </small>
          <input type="number" min={0} {...bind("gpsVehicles")} />
        </label>
      </div>
      {gps > 0 && (
        <>
          <label>
            Contact phone
            <small>Our team calls you to install the GPS.</small>
            <input type="tel" required maxLength={30} autoComplete="tel" {...bind("contactPhone")} />
          </label>
          <label>
            City
            <input required maxLength={100} autoComplete="address-level2" {...bind("city")} />
          </label>
        </>
      )}
      {total > 100 ? (
        <p className="fp-panel__error" role="alert">
          For more than 100 vehicles, <a href="/#contact">Contact us</a>.
        </p>
      ) : (
        total > plan.max && (
          <p className="fp-panel__error" role="alert">
            The {plan.name} plan allows up to {plan.max} vehicles. <a href={PLANS_URL}>Change plan</a>
          </p>
        )
      )}
      <div className="fp-signup__actions">
        {back}
        <Button type="submit" disabled={total === 0 || total > plan.max}>
          Continue
        </Button>
      </div>
    </form>
  );
}
