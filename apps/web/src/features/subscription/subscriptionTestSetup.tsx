import { afterEach, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Subscription } from "../../model/subscription";
import { openCheckout } from "../../services/checkout";
import { fetchSubscription, updateSubscription } from "../../services/subscriptionService";
import { LanguageProvider } from "../shared/language";
import { SubscriptionPage } from "./SubscriptionPage";

vi.mock("../../services/subscriptionService", () => ({
  fetchSubscription: vi.fn(),
  updateSubscription: vi.fn(),
}));
vi.mock("../../services/checkout", async (importOriginal) => {
  const actual = await importOriginal<typeof import("../../services/checkout")>();
  return { ...actual, openCheckout: vi.fn() };
});
vi.mock("../vehicles/useVehicleList", () => ({
  useVehicleList: () => ({
    state: "ready",
    rows: [{ id: "v1" }, { id: "v2" }, { id: "v3" }],
    data: [],
    retry: vi.fn(),
  }),
}));

export const fetchMock = vi.mocked(fetchSubscription);
export const updateMock = vi.mocked(updateSubscription);
export const openMock = vi.mocked(openCheckout);

export const fleet: Subscription = {
  plan: "FLEET",
  status: "ACTIVE",
  graceUntil: null,
  maxVehicles: 25,
  historyDays: 30,
  phoneVehicles: 2,
  gpsVehicles: 8,
};

export function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retryDelay: 0, gcTime: 0 } },
  });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <SubscriptionPage accessToken="t" />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

export const summary = () => screen.getByRole("region", { name: "Current subscription" });
/** The form opens with the main button (FTW-281). */
export const openForm = async () => fireEvent.click(await screen.findByRole("button", { name: "Change plan or vehicles" }));
export const form = () => screen.getByRole("form", { name: "Change vehicles or plan" });

afterEach(() => {
  cleanup();
  localStorage.clear();
  vi.clearAllMocks();
  vi.restoreAllMocks();
});

