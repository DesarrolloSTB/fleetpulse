import type { Dispatch, FormEvent, SetStateAction } from "react";
import { Button, liquidGlass } from "@fleetpulse/ui";
import { money, PLANS, PLANS_URL, SIGN_IN_URL, type PlanSlug } from "./plans";
import type { Bind, SignupForm } from "./signupForm";

type Plan = (typeof PLANS)[PlanSlug];

interface AccountStepProps {
  plan: Plan;
  company: boolean;
  form: SignupForm;
  setForm: Dispatch<SetStateAction<SignupForm>>;
  bind: Bind;
  emailTaken: boolean;
  next: (event: FormEvent) => void;
}

export function AccountStep({ plan, company, form, setForm, bind, emailTaken, next }: AccountStepProps) {
  return (
    <form className="fp-signup__card fp-glass" ref={liquidGlass} aria-label="Create your account" onSubmit={next}>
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
  );
}
