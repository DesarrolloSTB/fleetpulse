import { ApiError } from "../../services/apiClient";

const numberOf = (details: Record<string, unknown> | undefined, key: string): number | null => {
  const value = details?.[key];
  return typeof value === "number" ? value : null;
};

/** User-facing message for every error of PUT /v1/account/subscription. */
export function subscriptionErrorMessage(error: unknown, fallback = "Could not update the subscription. Try again."): string {
  if (!(error instanceof ApiError)) return fallback;
  switch (error.code) {
    case "NO_ACCOUNT":
      return "Your user has no account.";
    case "MAIN_ADMIN_REQUIRED":
      return "Only the main admin can manage the subscription";
    case "PLAN_LIMIT_REACHED": {
      const max = numberOf(error.details, "maxVehicles");
      const remove = numberOf(error.details, "removeFirst");
      if (max !== null) {
        return `This plan allows up to ${max} vehicles. Remove ${remove ?? "some"} vehicles first.`;
      }
      return `The paid vehicles do not cover your registered vehicles. Remove ${remove ?? "some"} vehicles first.`;
    }
    case "REMOVE_USERS_FIRST": {
      const remove = numberOf(error.details, "removeFirst");
      return `The Personal plan has no other users. Remove ${remove ?? "the extra"} users first.`;
    }
    case "NO_SUBSCRIPTION":
      return "There is no paid subscription to cancel.";
    case "PAYMENT_UNAVAILABLE":
      return "Payments are not available now. Try again later.";
    case "PAYMENT_IN_PROGRESS":
      return "Another payment or change is being processed. Try again in a minute.";
    case "CANCELED":
      return "The subscription is canceled.";
    case "INVALID_VEHICLE_COUNT":
      return "Choose at least one paid vehicle.";
    default:
      return fallback;
  }
}
