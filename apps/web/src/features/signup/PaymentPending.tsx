import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import { cameBackPaid } from "../../services/checkout";
import { PendingPaymentAction } from "../subscription/PendingPaymentAction";

/** Last step of the sign-up, and the only screen of an account in PENDING_PAYMENT after login. */
export function PaymentPending({ accessToken, children }: { accessToken?: string; children: ReactNode }) {
  if (cameBackPaid()) {
    return (
      <section className="fp-signup__card fp-glass" ref={liquidGlass} aria-label="Payment received">
        <h1>Payment received</h1>
        <p role="status">Your account opens in a few seconds.</p>
        {children}
      </section>
    );
  }
  return (
    <section className="fp-signup__card fp-glass" ref={liquidGlass} aria-label="Complete your payment">
      <h1>Complete your payment</h1>
      <p>Your account is created. It starts working when the payment is made.</p>
      <p className="fp-signup__note">Accounts without payment are deleted after 7 days.</p>
      {accessToken && <PendingPaymentAction accessToken={accessToken} />}
      {children}
    </section>
  );
}
