import { useMutation } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { ApiError } from "../../services/apiClient";
import { isCheckoutUrl, openCheckout } from "../../services/checkout";
import { updateSubscription } from "../../services/subscriptionService";
import { subscriptionErrorMessage } from "./subscriptionErrors";

/** Button on "Complete your payment": asks for a new Stripe Checkout Session and opens it. */
export function PendingPaymentAction({ accessToken }: { accessToken: string }) {
  const checkout = useMutation({
    mutationFn: async () => {
      const subscription = await updateSubscription(accessToken, {});
      if (!isCheckoutUrl(subscription.checkoutUrl)) throw new Error("NO_CHECKOUT_URL");
      return subscription.checkoutUrl;
    },
    onSuccess: (url) => openCheckout(url),
  });
  const message = checkout.error instanceof ApiError
    ? subscriptionErrorMessage(checkout.error, "Could not start the payment. Try again.")
    : "Could not start the payment. Try again.";

  return (
    <>
      {checkout.isError && <p className="fp-panel__error" role="alert">{message}</p>}
      <div className="fp-signup__actions">
        <Button type="button" disabled={checkout.isPending} onClick={() => checkout.mutate()}>
          {checkout.isError ? "Try again" : "Continue to payment"}
        </Button>
      </div>
    </>
  );
}
