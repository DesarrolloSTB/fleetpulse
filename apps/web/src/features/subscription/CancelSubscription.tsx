import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import { useTexts } from "../shared/language";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { SUBSCRIPTION_TEXTS } from "./texts";
import { useUpdateSubscription } from "./useSubscription";

export function CancelSubscription({ accessToken }: { accessToken: string }) {
  const t = useTexts(SUBSCRIPTION_TEXTS);
  const [confirming, setConfirming] = useState(false);
  const cancel = useUpdateSubscription(accessToken);
  const error = cancel.isError && (
    <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(cancel.error, t)}</p>
  );

  if (!confirming) {
    return (
      <section className="fp-subscription__cancel" aria-label={t.cancel}>
        {error}
        {cancel.isSuccess && (
          <p role="status">{t.willEnd}</p>
        )}
        <button type="button" onClick={() => setConfirming(true)}>{t.cancel}</button>
      </section>
    );
  }

  return (
    <section className="fp-signup__card" aria-label={t.confirmCancel}>
      <h2>{t.cancelTitle}</h2>
      <p>{t.willEnd} {t.untilThen}</p>
      {error}
      <div className="fp-signup__actions">
        <Button type="button" variant="secondary" disabled={cancel.isPending} onClick={() => setConfirming(false)}>{t.keep}</Button>
        <Button
          type="button"
          disabled={cancel.isPending}
          onClick={() => cancel.mutate({ cancel: true }, { onSuccess: () => setConfirming(false) })}
        >
          {t.confirmCancel}
        </Button>
      </div>
    </section>
  );
}
