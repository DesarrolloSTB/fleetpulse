import type { ReactNode } from "react";
import { liquidGlass } from "@fleetpulse/ui";
import { cameBackPaid } from "../../services/checkout";
import { useTexts } from "../shared/language";
import { PendingPaymentAction } from "../subscription/PendingPaymentAction";
import { SIGNUP_TEXTS } from "./texts";

/** Last step of the sign-up, and the only screen of an account in PENDING_PAYMENT after login. */
export function PaymentPending({ accessToken, children }: { accessToken?: string; children: ReactNode }) {
  const t = useTexts(SIGNUP_TEXTS);
  if (cameBackPaid()) {
    return (
      <section className="fp-signup__card fp-glass" ref={liquidGlass} aria-label={t.received}>
        <h1>{t.received}</h1>
        <p role="status">{t.receivedText}</p>
        {children}
      </section>
    );
  }
  return (
    <section className="fp-signup__card fp-glass" ref={liquidGlass} aria-label={t.complete}>
      <h1>{t.complete}</h1>
      <p>{t.completeText}</p>
      <p className="fp-signup__note">{t.deleted}</p>
      {accessToken && <PendingPaymentAction accessToken={accessToken} />}
      {children}
    </section>
  );
}
