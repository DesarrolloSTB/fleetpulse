import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { fetchAlerts } from "../../services/alertService";
import { fetchVehicles } from "../../services/vehicleService";
import { AlertsPage } from "./AlertsPage";

vi.mock("../../services/alertService", () => ({ fetchAlerts: vi.fn() }));
vi.mock("../../services/vehicleService", () => ({ fetchVehicles: vi.fn() }));

const activeAlert: Alert = {
  id: "a1", vehicleId: "v1", type: "OVER_SPEED", value: "82 km/h", startedAt: "2026-10-12T10:00:00Z", closedAt: null,
};
const closedAlert: Alert = {
  id: "a2", vehicleId: "v1", type: "NO_SIGNAL", value: null, startedAt: "2026-10-11T10:00:00Z", closedAt: "2026-10-11T11:00:00Z",
};
const vehicle: Vehicle = {
  id: "v1", plate: "PBA-1234", type: "TRUCK", model: "Hino", device: { type: "GT06" },
};

function renderPage(phone = false) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AlertsPage accessToken="token" phone={phone} onSignIn={vi.fn()} />
    </QueryClientProvider>,
  );
}

describe("AlertsPage", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
    vi.useRealTimers();
  });

  it("shows loading, then open alerts before closed alerts and filters all", async () => {
    vi.mocked(fetchAlerts).mockImplementation(async (_token, active) => active ? [activeAlert] : [closedAlert, activeAlert]);
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
    renderPage();

    expect(screen.getByRole("status").textContent).toBe("Loading alerts…");
    const open = await screen.findByText("Speed limit exceeded");
    expect(open.parentElement?.textContent).toContain("PBA-1234");
    expect(screen.getByText("82 km/h")).toBeTruthy();
    expect(vi.mocked(fetchAlerts)).toHaveBeenCalledWith("token", true);

    fireEvent.click(screen.getByRole("button", { name: "All" }));
    const items = await screen.findAllByRole("listitem");
    expect(items).toHaveLength(2);
    expect(within(items[0]!).getByText("Speed limit exceeded")).toBeTruthy();
    expect(within(items[1]!).getByText("No signal")).toBeTruthy();
    expect(within(items[1]!).getByText("Ended")).toBeTruthy();
    expect(vi.mocked(fetchAlerts)).toHaveBeenLastCalledWith("token", undefined);
  });

  it("shows where an SOS was sent, or that its location is unknown", async () => {
    const sos: Alert = { id: "s1", vehicleId: "v1", type: "SOS", startedAt: "2026-10-12T10:00:00Z" };
    vi.mocked(fetchAlerts).mockResolvedValue([
      { ...sos, lat: -0.2, lon: -78.5, positionAt: "2026-10-12T09:00:00Z" },
      { ...sos, id: "s2" },
    ]);
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
    renderPage();

    expect(await screen.findByText(/^-0\.20000, -78\.50000 \(.*2026.*\)$/)).toBeTruthy();
    expect(screen.getByText("Unknown")).toBeTruthy();
  });

  it("retries a failed request", async () => {
    vi.mocked(fetchAlerts).mockRejectedValue(new Error("network"));
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
    renderPage();

    // The query tries again two times before it shows the error.
    expect(await screen.findByRole("alert", undefined, { timeout: 5000 })).toBeTruthy();
    vi.mocked(fetchAlerts).mockResolvedValue([activeAlert]);
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("Speed limit exceeded")).toBeTruthy();
  });

  it("shows empty and expired-session states", async () => {
    vi.mocked(fetchAlerts).mockResolvedValue([]);
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
    renderPage();
    expect(await screen.findByText("No alerts found.")).toBeTruthy();
    cleanup();

    vi.mocked(fetchAlerts).mockRejectedValue(new ApiError(401, "UNAUTHORIZED"));
    renderPage();
    expect(await screen.findByText("Your session has expired.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Sign in" })).toBeTruthy();
  });

  it("uses readable names for every alert type and a dash when a plate is unavailable", async () => {
    const types: Alert["type"][] = ["SOS", "OFF_ROUTE", "OVER_SPEED", "LOW_BATTERY", "POWER_CUT", "NO_SIGNAL", "ENGINE_ON"];
    vi.mocked(fetchAlerts).mockResolvedValue(types.map((type, index) => ({
      id: `a${index}`, vehicleId: "missing", type, startedAt: "2026-10-12T10:00:00Z", value: null, closedAt: null,
    })));
    vi.mocked(fetchVehicles).mockResolvedValue([]);
    renderPage();

    for (const label of ["Emergency SOS", "Off route", "Speed limit exceeded", "Low battery", "No signal", "Engine turned on"]) {
      expect(await screen.findByText(label)).toBeTruthy();
    }
    expect(screen.getAllByText("—")).toHaveLength(types.length);
  });

  it("leaves the heading to the phone shell in the driver app", async () => {
    vi.mocked(fetchAlerts).mockResolvedValue([]);
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
    renderPage(true);
    expect(await screen.findByText("No alerts found.")).toBeTruthy();
    expect(screen.queryByRole("heading")).toBeNull();
  });

  it("refreshes open alerts every 15 seconds", async () => {
    vi.useFakeTimers();
    vi.mocked(fetchAlerts).mockResolvedValue([activeAlert]);
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle]);
    renderPage();
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
      await vi.advanceTimersByTimeAsync(0);
    });

    await act(async () => {
      await vi.advanceTimersByTimeAsync(15_000);
    });
    expect(fetchAlerts).toHaveBeenCalledTimes(2);
  });
});
