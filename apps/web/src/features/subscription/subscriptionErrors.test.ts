import { describe, expect, it } from "vitest";
import { ApiError } from "../../services/apiClient";
import { subscriptionErrorMessage } from "./subscriptionErrors";
import { SUBSCRIPTION_TEXTS } from "./texts";

describe("subscriptionErrorMessage", () => {
  it("explains plan and user limits", () => {
    expect(
      subscriptionErrorMessage(new ApiError(409, "PLAN_LIMIT_REACHED", { maxVehicles: 3, removeFirst: 7 }), SUBSCRIPTION_TEXTS.en),
    ).toBe("This plan allows up to 3 vehicles. Remove 7 vehicles first.");
    expect(subscriptionErrorMessage(new ApiError(409, "REMOVE_USERS_FIRST", { removeFirst: 2 }), SUBSCRIPTION_TEXTS.en)).toBe(
      "The Personal plan has no other users. Remove 2 users first.",
    );
  });

  it("explains cancel, payment and main-admin errors", () => {
    expect(subscriptionErrorMessage(new ApiError(409, "NO_SUBSCRIPTION"), SUBSCRIPTION_TEXTS.en)).toBe(
      "There is no paid subscription to cancel.",
    );
    expect(subscriptionErrorMessage(new ApiError(503, "PAYMENT_UNAVAILABLE"), SUBSCRIPTION_TEXTS.en)).toBe(
      "Payments are not available now. Try again later.",
    );
    expect(subscriptionErrorMessage(new ApiError(403, "MAIN_ADMIN_REQUIRED"), SUBSCRIPTION_TEXTS.en)).toBe(
      "Only the main admin can manage the subscription",
    );
  });

  it("falls back for unknown errors", () => {
    expect(subscriptionErrorMessage(new Error("boom"), SUBSCRIPTION_TEXTS.en)).toBe("Could not update the subscription. Try again.");
  });
});
