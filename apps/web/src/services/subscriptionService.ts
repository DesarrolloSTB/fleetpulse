import type { Subscription, SubscriptionUpdate } from "../model/subscription";
import { apiGet, apiPut } from "./apiClient";

/** GET /api/v1/account/subscription: plan, status, limits and paid vehicles of the account. */
export function fetchSubscription(accessToken: string): Promise<Subscription> {
  return apiGet<Subscription>("/v1/account/subscription", accessToken);
}

/** PUT /api/v1/account/subscription: change plan or paid vehicles, cancel or ask for a checkout. */
export function updateSubscription(accessToken: string, update: SubscriptionUpdate): Promise<Subscription> {
  return apiPut<Subscription>("/v1/account/subscription", accessToken, { ...update, cancel: update.cancel ?? false });
}
