import { Button } from "@fleetpulse/ui";
import type { Subscription } from "../../model/subscription";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { useUpdateSubscription } from "./useSubscription";

const dates = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });
const formatDate = (value: string) => dates.format(new Date(value));

export interface StatusNoticeProps {
  accessToken: string;
  subscription: Subscription;
}

/** GRACE and READ_ONLY banners with Pay now, which asks the API for the Stripe portal. */
export function StatusNotice({ accessToken, subscription }: StatusNoticeProps) {
  const update = useUpdateSubscription(accessToken);
  const error = update.isError && (
    <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(update.error)}</p>
  );

  if (subscription.status === "GRACE") {
    return (
      <div className="fp-subscription__notice">
        <div role="alert">
          <p>
            Your last payment failed.{" "}
            {subscription.graceUntil
              ? `Pay before ${formatDate(subscription.graceUntil)} to avoid read-only mode.`
              : "Pay now to keep your account active."}
          </p>
        </div>
        {error}
        <div className="fp-subscription__actions">
          <Button type="button" disabled={update.isPending} onClick={() => update.mutate({})}>Pay now</Button>
        </div>
      </div>
    );
  }

  if (subscription.status === "READ_ONLY") {
    return (
      <div className="fp-subscription__notice">
        <div role="alert">
          <p>
            Your account is read-only. You cannot add vehicles, use trips or AI until you pay.
            The map and alerts keep working.
          </p>
          {subscription.graceUntil && (
            <p>The account will be canceled on {formatDate(subscription.graceUntil)} if it is not paid.</p>
          )}
        </div>
        {error}
        <div className="fp-subscription__actions">
          <Button type="button" disabled={update.isPending} onClick={() => update.mutate({})}>Pay now</Button>
        </div>
      </div>
    );
  }

  if (subscription.status === "CANCELED") {
    return <p className="fp-subscription__notice" role="status">This subscription is canceled.</p>;
  }
  return null;
}
