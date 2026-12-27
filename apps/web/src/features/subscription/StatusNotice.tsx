import { Button } from "@fleetpulse/ui";
import type { Subscription } from "../../model/subscription";
import { timeLabel } from "../shared/format";
import { useLanguage } from "../shared/language";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { SUBSCRIPTION_TEXTS } from "./texts";
import { useUpdateSubscription } from "./useSubscription";

export interface StatusNoticeProps {
  accessToken: string;
  subscription: Subscription;
}

/** GRACE and READ_ONLY banners with Pay now, which asks the API for the Stripe portal. */
export function StatusNotice({ accessToken, subscription }: StatusNoticeProps) {
  const [language] = useLanguage();
  const t = SUBSCRIPTION_TEXTS[language];
  const update = useUpdateSubscription(accessToken);
  const error = update.isError && (
    <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(update.error, t)}</p>
  );

  if (subscription.status === "GRACE") {
    return (
      <div className="fp-subscription__notice">
        <div role="alert">
          <p>
            {t.paymentFailed}{" "}
            {subscription.graceUntil
              ? t.payBefore(timeLabel(subscription.graceUntil, language))
              : t.payToKeep}
          </p>
        </div>
        {error}
        <div className="fp-subscription__actions">
          <Button type="button" disabled={update.isPending} onClick={() => update.mutate({})}>{t.payNow}</Button>
        </div>
      </div>
    );
  }

  if (subscription.status === "READ_ONLY") {
    return (
      <div className="fp-subscription__notice">
        <div role="alert">
          <p>{t.readOnly}</p>
          {subscription.graceUntil && (
            <p>{t.cancelsOn(timeLabel(subscription.graceUntil, language))}</p>
          )}
        </div>
        {error}
        <div className="fp-subscription__actions">
          <Button type="button" disabled={update.isPending} onClick={() => update.mutate({})}>{t.payNow}</Button>
        </div>
      </div>
    );
  }

  if (subscription.status === "CANCELED") {
    return <p className="fp-subscription__notice" role="status">{t.canceled}</p>;
  }
  return null;
}
