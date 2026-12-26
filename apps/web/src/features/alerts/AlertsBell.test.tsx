import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import type { Vehicle } from "../../model/vehicle";
import { fetchAlertsBetween } from "../../services/alertService";
import { fetchVehicles } from "../../services/vehicleService";
import { AlertsBell } from "./AlertsBell";

vi.mock("../../services/alertService", () => ({ fetchAlertsBetween: vi.fn() }));
vi.mock("../../services/vehicleService", () => ({ fetchVehicles: vi.fn() }));

const at = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();
const alert = (id: string, minutes: number): Alert => ({ id, vehicleId: "v1", type: "OVER_SPEED", startedAt: at(minutes) });
const vehicle: Vehicle = { id: "v1", plate: "ABC-1234", type: "TRUCK", model: "Hino", device: { type: "GT06" } };
const onNavigate = vi.fn();

function renderBell() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <AlertsBell accessToken="t" onNavigate={onNavigate} />
    </QueryClientProvider>,
  );
}
/** jsdom has no popover: say what the browser says when it opens. */
const open = () => fireEvent(screen.getByLabelText("Alerts of today", { selector: "section" }), Object.assign(new Event("toggle"), { newState: "open" }));

describe("AlertsBell", () => {
  beforeEach(() => vi.mocked(fetchVehicles).mockResolvedValue([vehicle]));
  afterEach(() => {
    cleanup();
    localStorage.clear();
    vi.clearAllMocks();
  });

  it("counts the alerts that started after the last time it was open", async () => {
    localStorage.setItem("fleetpulse-alerts-seen", at(10));
    vi.mocked(fetchAlertsBetween).mockResolvedValue([alert("a", 1), alert("b", 5), alert("c", 30)]);
    renderBell();
    expect(await screen.findByRole("button", { name: "Alerts of today, 2 new" })).toBeTruthy();
    open();
    expect(screen.getAllByRole("listitem")).toHaveLength(3);
    expect(screen.getByRole("button", { name: "Alerts of today" })).toBeTruthy();
    cleanup();
    renderBell();
    expect(await screen.findByRole("button", { name: "Alerts of today" })).toBeTruthy();
  });

  it("opens the screen with the vehicle of one alert, or with every alert", async () => {
    vi.mocked(fetchAlertsBetween).mockResolvedValue([alert("a", 1)]);
    renderBell();
    await screen.findByRole("button", { name: "Alerts of today, 1 new" });
    open();
    fireEvent.click(screen.getByText("ABC-1234").closest("button")!);
    expect(onNavigate).toHaveBeenLastCalledWith("alerts", "v1");
    fireEvent.click(screen.getByRole("button", { name: "See all alerts" }));
    expect(onNavigate).toHaveBeenLastCalledWith("alerts");
  });

  it("says that there are no alerts today", async () => {
    vi.mocked(fetchAlertsBetween).mockResolvedValue([]);
    renderBell();
    open();
    expect(await screen.findByText("No alerts today")).toBeTruthy();
  });
});
