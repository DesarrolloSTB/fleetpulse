import { describe, expect, it, vi } from "vitest";
import { fireEvent, screen, within } from "@testing-library/react";
import { ApiError } from "../../services/apiClient";
import { fetchMock, fleet, form, openMock, renderPage, summary, updateMock } from "./subscriptionTestSetup";

describe("SubscriptionPage", () => {
  it("changes plan and vehicles, then opens a valid HTTPS checkoutUrl", async () => {
    fetchMock.mockResolvedValue(fleet);
    updateMock.mockResolvedValue({ ...fleet, checkoutUrl: "https://checkout.stripe.test/session/1" });
    renderPage();
    await screen.findByRole("region", { name: "Current subscription" });

    fireEvent.change(screen.getByLabelText("Plan"), { target: { value: "business" } });
    expect(within(form()).getByText("$142 / month")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Update subscription" }));

    await vi.waitFor(() =>
      expect(updateMock).toHaveBeenCalledWith("t", { plan: "BUSINESS", phoneVehicles: 2, gpsVehicles: 8 }),
    );
    await vi.waitFor(() => expect(openMock).toHaveBeenCalledWith("https://checkout.stripe.test/session/1"));
  });

  it("shows the updated data when there is no checkoutUrl", async () => {
    fetchMock.mockResolvedValue(fleet);
    updateMock.mockResolvedValue({
      ...fleet,
      plan: "PERSONAL",
      maxVehicles: 3,
      historyDays: 7,
      phoneVehicles: 2,
      gpsVehicles: 0,
    });
    renderPage();
    await screen.findByRole("region", { name: "Current subscription" });

    fireEvent.change(screen.getByLabelText("Plan"), { target: { value: "personal" } });
    fireEvent.change(screen.getByLabelText("GPS vehicles"), { target: { value: "0" } });
    fireEvent.click(screen.getByRole("button", { name: "Update subscription" }));

    await vi.waitFor(() =>
      expect(updateMock).toHaveBeenCalledWith("t", { plan: "PERSONAL", phoneVehicles: 2, gpsVehicles: 0 }),
    );
    expect(await within(summary()).findByText("Personal")).toBeTruthy();
    expect(within(summary()).getByText("7 days")).toBeTruthy();
    expect(within(summary()).getByText("$8 / month")).toBeTruthy();
    expect(screen.getByRole("status").textContent).toBe("Subscription updated.");
    expect(openMock).not.toHaveBeenCalled();
  });

  it("hides \"Payment received\" after another change", async () => {
    window.history.replaceState(null, "", "/app/account/subscription?checkout=success");
    fetchMock.mockResolvedValue(fleet);
    updateMock.mockResolvedValue(fleet);
    renderPage();
    expect(await screen.findByText(/Payment received/)).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Cancel subscription" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm cancellation" }));

    await screen.findByText("Your subscription will end at the end of the paid period.");
    expect(screen.queryByText(/Payment received/)).toBeNull();
    expect(window.location.search).toBe("");
  });

  it("does not open a checkoutUrl that is not HTTPS", async () => {
    fetchMock.mockResolvedValue(fleet);
    updateMock.mockResolvedValue({
      ...fleet,
      plan: "PERSONAL",
      maxVehicles: 3,
      historyDays: 7,
      phoneVehicles: 2,
      gpsVehicles: 0,
      checkoutUrl: "http://insecure.test/pay",
    });
    renderPage();
    await screen.findByRole("region", { name: "Current subscription" });

    fireEvent.change(screen.getByLabelText("Plan"), { target: { value: "personal" } });
    fireEvent.change(screen.getByLabelText("GPS vehicles"), { target: { value: "0" } });
    fireEvent.click(screen.getByRole("button", { name: "Update subscription" }));

    expect(await within(summary()).findByText("Personal")).toBeTruthy();
    expect(openMock).not.toHaveBeenCalled();
  });

  it("shows the limit error from the API", async () => {
    fetchMock.mockResolvedValue(fleet);
    updateMock.mockRejectedValue(new ApiError(409, "PLAN_LIMIT_REACHED", { maxVehicles: 3, removeFirst: 7 }));
    renderPage();
    await screen.findByRole("region", { name: "Current subscription" });

    fireEvent.click(screen.getByRole("button", { name: "Update subscription" }));
    expect((await screen.findByRole("alert")).textContent).toBe(
      "This plan allows up to 3 vehicles. Remove 7 vehicles first.",
    );
  });
});
