import { useMutation } from "@tanstack/react-query";
import { Button } from "@fleetpulse/ui";
import { isCheckoutUrl, openCheckout } from "../../services/checkout";
import { updateSubscription } from "../../services/subscriptionService";
import { useTexts } from "../shared/language";
import { SHARED_TEXTS } from "../shared/texts";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { SUBSCRIPTION_TEXTS } from "./texts";

/** Button on "Complete your payment": asks for a new Stripe Checkout Session and opens it. */
export function PendingPaymentAction({ accessToken }: { accessToken: string }) {
  const t = useTexts(SUBSCRIPTION_TEXTS);
  const { tryAgain } = useTexts(SHARED_TEXTS);
  const checkout = useMutation({
    mutationFn: async () => {
      const subscription = await updateSubscription(accessToken, {});
      if (!isCheckoutUrl(subscription.checkoutUrl)) throw new Error("NO_CHECKOUT_URL");
      return subscription.checkoutUrl;
    },
    onSuccess: (url) => openCheckout(url),
  });

  return (
    <>
      {checkout.isError && <p className="fp-panel__error" role="alert">{subscriptionErrorMessage(checkout.error, t, t.paymentNotStarted)}</p>}
      <div className="fp-signup__actions">
        <Button type="button" disabled={checkout.isPending} onClick={() => checkout.mutate()}>
          {checkout.isError ? tryAgain : t.goToPayment}
        </Button>
      </div>
    </>
  );
}
