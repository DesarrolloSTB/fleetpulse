import { ApiError } from "../../services/apiClient";
import type { SUBSCRIPTION_TEXTS } from "./texts";

const numberOf = (details: Record<string, unknown> | undefined, key: string) => {
  const value = details?.[key];
  return typeof value === "number" ? value : undefined;
};

/** User-facing message for every error of PUT /v1/account/subscription. */
export function subscriptionErrorMessage(error: unknown, t: typeof SUBSCRIPTION_TEXTS.en, fallback = t.notUpdated): string {
  if (!(error instanceof ApiError)) return fallback;
  const remove = numberOf(error.details, "removeFirst");
  switch (error.code) {
    case "MAIN_ADMIN_REQUIRED":
      return t.mainAdminOnly;
    case "PLAN_LIMIT_REACHED": {
      const max = numberOf(error.details, "maxVehicles");
      return max === undefined ? t.paidLimit(remove) : t.planLimit(max, remove);
    }
    case "REMOVE_USERS_FIRST":
      return t.removeUsers(remove);
    default:
      return t.errors[error.code ?? ""] ?? fallback;
  }
}
