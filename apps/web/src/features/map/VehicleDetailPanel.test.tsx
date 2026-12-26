import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Role } from "../../model/user";
import { fetchShareLinks } from "../../services/shareLinkService";
import { fetchStats } from "../../services/statsService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleDetailPanel } from "./VehicleDetailPanel";

vi.mock("../../services/shareLinkService", () => ({
  fetchShareLinks: vi.fn(),
  createShareLink: vi.fn(),
  revokeShareLink: vi.fn(),
}));

vi.mock("../../services/statsService", () => ({ fetchStats: vi.fn() }));

vi.mock("../vehicles/PhoneGpsControls", () => ({ PhoneGpsControls: ({ plate }: { plate: string }) => <p>{`phone GPS of ${plate}`}</p> }));

const row = (over: Partial<VehicleRow> = {}): VehicleRow => ({
  id: "1",
  plate: "PBA-1234",
  model: "Toyota Hilux",
  type: "PICKUP",
  deviceType: "GT06",
  status: "online",
  speed: "43 km/h",
  lastPosition: "10/12/26, 10:05 AM",
  position: [-2.19, -79.88],
  ignition: null,
  battery: "—",
  ...over,
});

function renderPanel(over: Partial<VehicleRow> = {}, role: Role | null = "ACCOUNT_ADMIN", canShareLinks = true, aboard = false, floating = true) {
  vi.mocked(fetchShareLinks).mockResolvedValue([]);
  const onNavigate = vi.fn();
  const onClose = vi.fn();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <VehicleDetailPanel
        row={row(over)}
        role={role}
        canShareLinks={canShareLinks}
        aboard={aboard}
        floating={floating}
        accessToken="t"
        onNavigate={onNavigate}
        onClose={onClose}
      />
    </QueryClientProvider>,
  );
  return { onClose, onNavigate };
}

describe("VehicleDetailPanel", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("shows the vehicle with its status and its data", () => {
    renderPanel({ gpsSignal: "GOOD", mobileSignal: "WEAK" });

    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    const facts = screen.getAllByRole("definition").map((dd) => dd.textContent);
    expect(facts).toEqual(["Toyota Hilux", "GT06", "43 km/h", "10/12/26, 10:05 AM", "Not available", "—", "Good", "Weak"]);
    expect(screen.getByText("Online").closest(".fp-badge--online")?.textContent).toBe("●Online");
  });

  it("does not show the mobile signal of a phone, which does not report it", () => {
    renderPanel({ deviceType: "PHONE", gpsSignal: "WEAK" });
    expect(screen.getByText("GPS signal").nextElementSibling?.textContent).toBe("Weak");
    expect(screen.queryByText("Mobile signal")).toBeNull();
  });

  it("has the SOS button only for who travels in the vehicle (FTW-187)", () => {
    renderPanel();
    expect(screen.queryByRole("button", { name: "SOS" })).toBeNull();
    cleanup();
    renderPanel({}, "VEHICLE_OWNER", true, true);
    fireEvent.click(screen.getByRole("button", { name: "SOS" }));
    expect(screen.getByRole("dialog", { name: "SOS" })).toBeTruthy();
  });

  it("offers the phone as GPS only to who carries it in the vehicle", () => {
    renderPanel();
    expect(screen.queryByText("phone GPS of PBA-1234")).toBeNull();
    cleanup();
    renderPanel({}, "ACCOUNT_ADMIN", true, true);
    expect(screen.getByText("phone GPS of PBA-1234")).toBeTruthy();
  });

  it.each([
    [true, "On"],
    [false, "Off"],
    [null, "Not available"],
  ])("shows the engine %s as %s", (ignition, text) => {
    renderPanel({ ignition });

    expect(screen.getByText("Engine").nextElementSibling?.textContent).toBe(text);
  });

  it("is glass over the map of a computer and a normal card under the map of a phone (FTW-243)", () => {
    renderPanel();
    expect(document.querySelector(".fp-vehicle-panel")?.className).toContain("fp-glass");
    cleanup();
    renderPanel({}, "ACCOUNT_ADMIN", true, false, false);
    expect(document.querySelector(".fp-vehicle-panel")?.className).not.toContain("fp-glass");
  });

  it("closes the panel with its close button", () => {
    const { onClose } = renderPanel();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledOnce();
  });

  it("enables Share for a user who may share links, and the other actions", () => {
    const { onNavigate } = renderPanel();
    fireEvent.click(screen.getByRole("button", { name: "History" }));
    expect(onNavigate).toHaveBeenCalledWith("history", "1");
    expect(screen.getByRole("button", { name: "Share" }).hasAttribute("disabled")).toBe(false);
    expect(screen.getByRole("button", { name: "Statistics" }).hasAttribute("disabled")).toBe(false);
    expect(screen.getByRole("button", { name: "Alerts" }).hasAttribute("disabled")).toBe(false);
  });

  it("hides Share when /v1/me says the user may not share links", () => {
    renderPanel({}, "ACCOUNT_ADMIN", false);

    expect(screen.queryByRole("button", { name: "Share" })).toBeNull();
    expect(screen.getByRole("button", { name: "Alerts" })).toBeTruthy();
  });

  it("opens the share dialog of the vehicle", async () => {
    renderPanel();

    fireEvent.click(screen.getByRole("button", { name: "Share" }));

    expect(await screen.findByRole("dialog", { name: "Share PBA-1234" })).toBeTruthy();
  });

  it("opens and closes the statistics of the vehicle", async () => {
    vi.mocked(fetchStats).mockResolvedValue([]);
    renderPanel({}, "VEHICLE_OWNER");
    fireEvent.click(screen.getByRole("button", { name: "Statistics" }));
    const dialog = await screen.findByRole("dialog", { name: "Statistics PBA-1234" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("hides History and Statistics from a driver but keeps its Share", () => {
    renderPanel({}, "DRIVER");

    expect(screen.getByRole("button", { name: "Share" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Alerts" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "History" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Statistics" })).toBeNull();
  });

  it("opens the alerts of the vehicle", () => {
    const { onNavigate } = renderPanel();
    fireEvent.click(screen.getByRole("button", { name: "Alerts" }));
    expect(onNavigate).toHaveBeenCalledWith("alerts", "1");
  });
});
