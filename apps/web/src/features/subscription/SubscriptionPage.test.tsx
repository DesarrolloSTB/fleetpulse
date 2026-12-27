import { describe, expect, it, vi } from "vitest";
import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { ApiError } from "../../services/apiClient";
import { fetchMock, fleet, openMock, renderPage, summary, updateMock } from "./subscriptionTestSetup";

describe("SubscriptionPage", () => {
  it("shows loading, error with retry, then the subscription data", async () => {
    fetchMock.mockRejectedValue(new Error("down"));
    renderPage();
    expect(screen.getByRole("status").textContent).toBe("Loading subscription…");
    expect((await screen.findByRole("alert")).textContent).toBe("Could not load the subscription.");

    fetchMock.mockResolvedValue(fleet);
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("region", { name: "Current subscription" })).toBeTruthy();
    expect(within(summary()).getByRole("heading").textContent).toBe("Fleet Active");
    expect(within(summary()).getByText("$112")).toBeTruthy();
    expect(summary().textContent).toContain("3 of 10 vehicles in use");
    expect(within(summary()).getByText("8 GPS · 2 phones as GPS")).toBeTruthy();
    expect(within(summary()).getByText(/Up to 25 vehicles · 30 days of history/)).toBeTruthy();
    expect(screen.queryByRole("form")).toBeNull();
  });

  it("speaks Spanish, also in the form and the cancellation", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    fetchMock.mockResolvedValue({ ...fleet, status: "GRACE", graceUntil: "2026-12-30T15:00:00Z" });
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toMatch(/Paga antes del 30 dic 2026/);
    expect(screen.getByRole("region", { name: "Suscripción actual" }).textContent).toContain("3 de 10 vehículos en uso");
    fireEvent.click(screen.getByRole("button", { name: "Cambiar plan o vehículos" }));
    expect(screen.getByLabelText("Vehículos con GPS")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancelar suscripción" }));
    expect(screen.getByRole("heading", { name: "¿Cancelar la suscripción?" })).toBeTruthy();
  });

  it("shows only the message to a second admin", async () => {
    fetchMock.mockRejectedValue(new ApiError(403, "MAIN_ADMIN_REQUIRED"));
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toBe("Only the main admin can manage the subscription");
    expect(screen.queryByRole("form", { name: "Change vehicles or plan" })).toBeNull();
  });

  it("confirms cancellation inside the page and never uses window.confirm", async () => {
    const confirmSpy = vi.spyOn(window, "confirm");
    fetchMock.mockResolvedValue(fleet);
    renderPage();
    await screen.findByRole("region", { name: "Current subscription" });

    fireEvent.click(screen.getByRole("button", { name: "Cancel subscription" }));
    expect(screen.getByText(/Your subscription will end at the end of the paid period/)).toBeTruthy();
    expect(screen.getByRole("button", { name: "Keep subscription" })).toBeTruthy();

    updateMock.mockRejectedValueOnce(new ApiError(409, "NO_SUBSCRIPTION"));
    fireEvent.click(screen.getByRole("button", { name: "Confirm cancellation" }));
    expect((await screen.findByRole("alert")).textContent).toBe("There is no paid subscription to cancel.");

    updateMock.mockResolvedValue(fleet);
    fireEvent.click(screen.getByRole("button", { name: "Confirm cancellation" }));
    await vi.waitFor(() => expect(updateMock).toHaveBeenLastCalledWith("t", { cancel: true }));
    expect(await screen.findByText("Your subscription will end at the end of the paid period.")).toBeTruthy();
    expect(confirmSpy).not.toHaveBeenCalled();
  });

  it("shows the GRACE warning, grace date and Pay now portal", async () => {
    const grace = { ...fleet, status: "GRACE" as const, graceUntil: "2026-12-30T15:00:00Z" };
    fetchMock.mockResolvedValue(grace);
    updateMock.mockResolvedValue({ ...grace, checkoutUrl: "https://billing.stripe.test/portal" });
    renderPage();
    const alert = await screen.findByRole("alert");
    expect(alert.textContent).toContain("Your last payment failed.");
    expect(alert.textContent).toContain("Pay before");
    expect(alert.textContent).toContain("2026");

    fireEvent.click(screen.getByRole("button", { name: "Pay now" }));
    await vi.waitFor(() => expect(updateMock).toHaveBeenCalledWith("t", {}));
    await vi.waitFor(() => expect(openMock).toHaveBeenCalledWith("https://billing.stripe.test/portal"));
  });

  it("shows the READ_ONLY banner and only shows a cancellation date when the API gives it", async () => {
    fetchMock.mockResolvedValue({ ...fleet, status: "READ_ONLY", graceUntil: null });
    renderPage();
    let alert = await screen.findByRole("alert");
    expect(alert.textContent).toContain("Your account is read-only.");
    expect(alert.textContent).toContain("add vehicles");
    expect(alert.textContent).not.toContain("canceled on");
    expect(screen.getByRole("button", { name: "Pay now" })).toBeTruthy();
    cleanup();

    fetchMock.mockResolvedValue({ ...fleet, status: "READ_ONLY", graceUntil: "2027-01-15T12:00:00Z" });
    renderPage();
    alert = await screen.findByRole("alert");
    expect(alert.textContent).toContain("canceled on");
    expect(alert.textContent).toContain("2027");
  });

  it("says the payment was received when Stripe sends the admin back", async () => {
    window.history.replaceState(null, "", "/?checkout=success");
    fetchMock.mockResolvedValue(fleet);
    renderPage();
    expect(await screen.findByText(/Payment received/)).toBeTruthy();
    window.history.replaceState(null, "", "/");
  });
});
