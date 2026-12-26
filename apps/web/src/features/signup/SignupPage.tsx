import { useState, type ChangeEvent, type FormEvent } from "react";
import { useMutation } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { ApiError } from "../../services/apiClient";
import { signup } from "../../services/userService";
import { AccountStep } from "./AccountStep";
import { GpsStep } from "./GpsStep";
import { PaymentPending } from "./PaymentPending";
import { SignupLayout } from "./SignupLayout";
import { SummaryStep } from "./SummaryStep";
import { PLANS, SIGN_IN_URL, totals, type PlanSlug } from "./plans";
import type { Bind, SignupForm } from "./signupForm";

/** Plan of ?plan=fleet, or null when it is missing or wrong (then there is no sign-up). */
export function planFrom(search: string): PlanSlug | null {
  const plan = new URLSearchParams(search).get("plan") ?? "";
  return Object.keys(PLANS).includes(plan) ? (plan as PlanSlug) : null;
}

export function SignupPage({ plan: slug }: { plan: PlanSlug }) {
  const plan = PLANS[slug];
  const company = slug !== "personal";
  const [step, setStep] = useState(0);
  // One state for steps 1 to 3, so Back does not lose what was typed.
  const [form, setForm] = useState<SignupForm>({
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
  const bind: Bind = (name) => ({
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
        <AccountStep plan={plan} company={company} form={form} setForm={setForm} bind={bind} emailTaken={emailTaken} next={next} />
      )}

      {step === 1 && <GpsStep plan={plan} bind={bind} gps={gps} total={total} back={back} next={next} />}

      {step === 2 && <SummaryStep plan={plan} gps={gps} phone={phone} price={price} mutation={mutation} back={back} />}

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
