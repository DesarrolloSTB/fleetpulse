import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { SubscriptionUpdate } from "../../model/subscription";
import { ApiError } from "../../services/apiClient";
import { cameBackPaid, forgetPayment, isCheckoutUrl, openCheckout } from "../../services/checkout";
import { fetchSubscription, updateSubscription } from "../../services/subscriptionService";

export function useSubscription(accessToken: string) {
  return useQuery({
    queryKey: ["subscription"],
    queryFn: () => fetchSubscription(accessToken),
    refetchInterval: cameBackPaid() ? 5_000 : false,
    retry: (failures, error) =>
      !(error instanceof ApiError && (error.status === 401 || error.status === 403)) && failures < 2,
  });
}

/** Sends a change, keeps the returned subscription on screen and opens an HTTPS checkout. */
export function useUpdateSubscription(accessToken: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (update: SubscriptionUpdate) => updateSubscription(accessToken, update),
    onSuccess: (subscription) => {
      forgetPayment();
      queryClient.setQueryData(["subscription"], subscription);
      void queryClient.invalidateQueries({ queryKey: ["me"] });
      if (isCheckoutUrl(subscription.checkoutUrl)) openCheckout(subscription.checkoutUrl);
    },
  });
}
