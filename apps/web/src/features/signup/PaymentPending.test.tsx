import { afterEach, describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ApiError } from "../../services/apiClient";
import { openCheckout } from "../../services/checkout";
import { updateSubscription } from "../../services/subscriptionService";
import { LanguageProvider } from "../shared/language";
import { PaymentPending } from "./PaymentPending";

vi.mock("../../services/subscriptionService", () => ({ updateSubscription: vi.fn() }));
vi.mock("../../services/checkout", async (importOriginal) => {
  const actual = await importOriginal<typeof import("../../services/checkout")>();
  return { ...actual, openCheckout: vi.fn() };
});

const updateMock = vi.mocked(updateSubscription);
const openMock = vi.mocked(openCheckout);
const pending = {
  plan: "FLEET" as const,
  status: "PENDING_PAYMENT" as const,
  graceUntil: null,
  maxVehicles: 25,
  historyDays: 30,
  phoneVehicles: 2,
  gpsVehicles: 8,
};

function renderPending() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageProvider>
        <PaymentPending accessToken="t">
          <button type="button">Logout</button>
        </PaymentPending>
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

describe("PaymentPending", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    window.history.replaceState(null, "", "/");
    vi.clearAllMocks();
    vi.restoreAllMocks();
  });

  it("asks for a new checkout and opens it", async () => {
    updateMock.mockResolvedValue({ ...pending, checkoutUrl: "https://checkout.stripe.test/session/1" });
    renderPending();
    fireEvent.click(screen.getByRole("button", { name: "Continue to payment" }));
    await vi.waitFor(() => expect(updateMock).toHaveBeenCalledWith("t", {}));
    await vi.waitFor(() => expect(openMock).toHaveBeenCalledWith("https://checkout.stripe.test/session/1"));
  });

  it("shows payment errors with Try again", async () => {
    updateMock.mockRejectedValueOnce(new ApiError(503, "PAYMENT_UNAVAILABLE"));
    renderPending();
    fireEvent.click(screen.getByRole("button", { name: "Continue to payment" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Payments are not available now. Try again later.");

    updateMock.mockResolvedValueOnce({ ...pending, checkoutUrl: "https://checkout.stripe.test/session/2" });
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    await vi.waitFor(() => expect(openMock).toHaveBeenCalledWith("https://checkout.stripe.test/session/2"));
  });

  it("speaks Spanish, also in the error", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    updateMock.mockRejectedValueOnce(new ApiError(500));
    renderPending();
    expect(screen.getByRole("heading", { name: "Completa tu pago" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Continuar al pago" }));
    expect((await screen.findByRole("alert")).textContent).toBe("No se pudo iniciar el pago. Intenta de nuevo.");
  });

  it("does not ask to pay again after the payment", () => {
    window.history.replaceState(null, "", "/?checkout=success");
    renderPending();
    expect(screen.getByRole("heading", { name: "Payment received" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Continue to payment" })).toBeNull();
  });
});
