import { useState } from "react";
import { Button } from "@fleetpulse/ui";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { useUpdateSubscription } from "./useSubscription";

export function CancelSubscription({ accessToken }: { accessToken: string }) {
  const [confirming, setConfirming] = useState(false);
  const cancel = useUpdateSubscription(accessToken);
  const error = cancel.isError && (
    <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(cancel.error)}</p>
  );

  if (!confirming) {
    return (
      <section className="fp-subscription__cancel" aria-label="Cancel subscription">
        {error}
        {cancel.isSuccess && (
          <p role="status">Your subscription will end at the end of the paid period.</p>
        )}
        <button type="button" onClick={() => setConfirming(true)}>Cancel subscription</button>
      </section>
    );
  }

  return (
    <section className="fp-signup__card" aria-label="Confirm cancellation">
      <h2>Cancel subscription?</h2>
      <p>Your subscription will end at the end of the paid period. You can keep using FleetPulse until then.</p>
      {error}
      <div className="fp-signup__actions">
        <Button type="button" variant="secondary" disabled={cancel.isPending} onClick={() => setConfirming(false)}>Keep subscription</Button>
        <Button
          type="button"
          disabled={cancel.isPending}
          onClick={() => cancel.mutate({ cancel: true }, { onSuccess: () => setConfirming(false) })}
        >
          Confirm cancellation
        </Button>
      </div>
    </section>
  );
}
