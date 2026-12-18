import { useState, type ChangeEvent, type FormEvent, type ReactNode } from "react";
import { useMutation } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import moonIcon from "../../assets/moon.svg";
import { Brand, useTheme } from "../../shell/AppShell";
import { ApiError } from "../../services/apiClient";
import { signup } from "../../services/userService";

// Prices of Jira FTW-185 (2026-12-17), the same as Plan.java in core-api. USD, without IVA.
const PLANS = {
  personal: { code: "PERSONAL", name: "Personal", phone: 4, gps: 8, max: 3 },
  fleet: { code: "FLEET", name: "Fleet", phone: 8, gps: 12, max: 25 },
  business: { code: "BUSINESS", name: "Business", phone: 11, gps: 15, max: 100 },
} as const;
export type PlanSlug = keyof typeof PLANS;
const GPS_INSTALL = 89;
const STEPS = ["Account", "GPS device", "Summary", "Payment"];
const SIGN_IN_URL = import.meta.env.BASE_URL;
export const PLANS_URL = "/#plans";

/** Plan of ?plan=fleet, or null when it is missing or wrong (then there is no sign-up). */
export function planFrom(search: string): PlanSlug | null {
  const plan = new URLSearchParams(search).get("plan") ?? "";
  return Object.keys(PLANS).includes(plan) ? (plan as PlanSlug) : null;
}

/** The GPS is paid once per vehicle; every vehicle pays its monthly price. */
export function totals(plan: PlanSlug, gps: number, phone: number) {
  const monthly = gps * PLANS[plan].gps + phone * PLANS[plan].phone;
  return { firstMonth: monthly + gps * GPS_INSTALL, monthly };
}

const money = (value: number) => `$${value}`;

// Header and stepper of the Figma landing page "Sign up flow" (D1-D4, M1-M4).
export function SignupLayout({ step, signIn = false, children }: { step: number; signIn?: boolean; children: ReactNode }) {
  const [theme, setTheme] = useTheme();
  return (
    <div className="fp-signup">
      <header className="fp-signup__header">
        <Brand />
        <span>
          <button
            type="button"
            className="fp-round"
            aria-label="Dark theme"
            aria-pressed={theme === "dark"}
            onClick={() => setTheme(theme === "dark" ? "light" : "dark")}
          >
            <span className="fp-icon" style={{ maskImage: `url("${moonIcon}")` }} aria-hidden="true" />
          </button>
          {signIn && (
            <>
              <small>Already have an account?</small>
              <a href={SIGN_IN_URL}>Sign in</a>
            </>
          )}
        </span>
      </header>
      <ol className="fp-stepper" aria-label="Sign up steps">
        {STEPS.map((label, i) => (
          <li key={label} className={i < step ? "is-done" : i === step ? "is-current" : undefined} aria-current={i === step ? "step" : undefined}>
            <span aria-hidden="true">{i < step ? "✓" : i + 1}</span>
            {label}
          </li>
        ))}
      </ol>
      {children}
    </div>
  );
}

/** Last step of the sign-up, and the only screen of an account in PENDING_PAYMENT after login. */
export function PaymentPending({ children }: { children: ReactNode }) {
  return (
    <section className="fp-signup__card" aria-label="Complete your payment">
      <h1>Complete your payment</h1>
      <p>Your account is created. It starts working when the payment is made.</p>
      <p className="fp-signup__note">Accounts without payment are deleted after 7 days.</p>
      {children}
    </section>
  );
}

export function SignupPage({ plan: slug }: { plan: PlanSlug }) {
  const plan = PLANS[slug];
  const company = slug !== "personal";
  const [step, setStep] = useState(0);
  // One state for steps 1 to 3, so Back does not lose what was typed.
  const [form, setForm] = useState({
    accountName: "",
    adminName: "",
    email: "",
    password: "",
    terms: false,
    phoneVehicles: 0,
    gpsVehicles: 0,
    contactPhone: "",
    city: "",
  });
  const bind = (name: Exclude<keyof typeof form, "terms">) => ({
    name,
    value: form[name],
    onChange: (event: ChangeEvent<HTMLInputElement>) =>
      setForm({ ...form, [name]: event.target.type === "number" ? Number(event.target.value) : event.target.value }),
  });
  const { gpsVehicles: gps, phoneVehicles: phone } = form;
  const total = gps + phone;
  const price = totals(slug, gps, phone);

  // The account is created only here, once (FTW-184): closing the page before saves nothing.
  const mutation = useMutation({
    mutationFn: () =>
      signup({
        plan: plan.code,
        accountName: company ? form.accountName : form.adminName,
        adminName: form.adminName,
        email: form.email,
        password: form.password,
        gpsVehicles: gps,
        phoneVehicles: phone,
        contactPhone: gps > 0 ? form.contactPhone : null,
        city: gps > 0 ? form.city : null,
      }),
    onSuccess: () => setStep(3),
    onError: (error) => error instanceof ApiError && error.status === 409 && setStep(0),
  });
  const emailTaken = mutation.error instanceof ApiError && mutation.error.status === 409;

  function next(event: FormEvent) {
    event.preventDefault();
    setStep(step + 1);
  }
  const back = (
    <Button type="button" variant="secondary" onClick={() => setStep(step - 1)}>
      Back
    </Button>
  );

  return (
    <SignupLayout step={step} signIn={step < 3}>
      {step === 0 && (
        <form className="fp-signup__card" aria-label="Create your account" onSubmit={next}>
          <h1>Create your account</h1>
          <p>You will be the account admin.</p>
          <div className="fp-signup__plan">
            <span>
              <strong>{plan.name} plan</strong>
              <small>
                {money(plan.phone)} with phone or {money(plan.gps)} with GPS, per vehicle per month
              </small>
            </span>
            <a href={PLANS_URL}>Change plan</a>
          </div>
          {company && (
            <label>
              Company name
              <input required maxLength={150} autoComplete="organization" {...bind("accountName")} />
            </label>
          )}
          <label>
            Full name
            <input required maxLength={150} autoComplete="name" {...bind("adminName")} />
          </label>
          <label>
            Email
            <input type="email" required maxLength={255} autoComplete="email" {...bind("email")} />
          </label>
          {emailTaken && (
            <p className="fp-panel__error" role="alert">
              This email already has an account. <a href={SIGN_IN_URL}>Sign in</a>
            </p>
          )}
          {/* Same rule as the passwordPolicy of the Keycloak realm, so Keycloak never rejects it. */}
          <label>
            Password
            <small>At least 8 characters, with an upper case letter, a lower case letter and a number.</small>
            <input
              type="password"
              required
              minLength={8}
              maxLength={128}
              pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,}"
              title="At least 8 characters, with an upper case letter, a lower case letter and a number"
              autoComplete="new-password"
              {...bind("password")}
            />
          </label>
          <label className="fp-signup__terms">
            <input type="checkbox" required checked={form.terms} onChange={(event) => setForm({ ...form, terms: event.target.checked })} />
            <span>
              I accept the <a href="/legal/terms-of-use">Terms of use</a> and the <a href="/legal/privacy-policy">Privacy policy</a>
            </span>
          </label>
          <div className="fp-signup__actions">
            <Button type="submit">Continue</Button>
          </div>
        </form>
      )}

      {step === 1 && (
        <form className="fp-signup__card" aria-label="GPS device" onSubmit={next}>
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
      )}

      {step === 2 && (
        <section className="fp-signup__card" aria-label="Summary">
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
      )}

      {step === 3 && (
        <PaymentPending>
          {/* The person signs in with the new account and sees this screen again (App.tsx). */}
          <a className="fp-button fp-button--primary" href={SIGN_IN_URL}>
            Sign in
          </a>
        </PaymentPending>
      )}
    </SignupLayout>
  );
}
