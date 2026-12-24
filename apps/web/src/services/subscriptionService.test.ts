import { afterEach, describe, expect, it, vi } from "vitest";
import { setApiBaseUrl } from "./apiClient";
import { fetchSubscription, updateSubscription } from "./subscriptionService";

const auth = { Accept: "application/json", Authorization: "Bearer t" };
const json = { ...auth, "Content-Type": "application/json" };
const subscription = {
  plan: "FLEET",
  status: "ACTIVE",
  graceUntil: null,
  maxVehicles: 25,
  historyDays: 30,
  phoneVehicles: 2,
  gpsVehicles: 8,
};

function mockFetch(body: unknown) {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(body), { status: 200 }));
  vi.stubGlobal("fetch", fetchMock);
  setApiBaseUrl("http://localhost:8000/api");
  return fetchMock;
}

describe("subscriptionService", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("reads the subscription with GET /v1/account/subscription", async () => {
    const fetchMock = mockFetch(subscription);
    await expect(fetchSubscription("t")).resolves.toEqual(subscription);
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/account/subscription", {
      headers: auth,
      signal: expect.any(AbortSignal),
    });
  });

  it("updates the subscription with PUT /v1/account/subscription", async () => {
    const update = { plan: "BUSINESS" as const, phoneVehicles: 2, gpsVehicles: 8 };
    const fetchMock = mockFetch({ ...subscription, checkoutUrl: "https://checkout.stripe.test/session/1" });
    await expect(updateSubscription("t", update)).resolves.toMatchObject({ checkoutUrl: "https://checkout.stripe.test/session/1" });
    expect(fetchMock).toHaveBeenCalledWith("http://localhost:8000/api/v1/account/subscription", {
      method: "PUT",
      headers: json,
      body: JSON.stringify({ ...update, cancel: false }),
    });
  });
});
