import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Role } from "../../model/user";
import { fetchShareLinks } from "../../services/shareLinkService";
import { fetchStats } from "../../services/statsService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LanguageProvider } from "../shared/language";
import { VehicleDetailPanel } from "./VehicleDetailPanel";

vi.mock("../../services/shareLinkService", () => ({
  fetchShareLinks: vi.fn(),
  createShareLink: vi.fn(),
  revokeShareLink: vi.fn(),
}));

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn(() => new Promise(() => {})) }));

vi.mock("../../services/statsService", () => ({ fetchStats: vi.fn() }));

vi.mock("./TodayTab", () => ({ TodayTab: ({ row }: { row: { plate: string } }) => <p>{`today of ${row.plate}`}</p> }));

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

function renderPanel(over: Partial<VehicleRow> = {}, role: Role | null = "ACCOUNT_ADMIN", canShare = true, aboard = false, floating = true) {
  vi.mocked(fetchShareLinks).mockResolvedValue([]);
  const onNavigate = vi.fn();
  const onClose = vi.fn();
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <VehicleDetailPanel
          row={row(over)}
          role={role}
          canShare={{ customer: false, personal: canShare }}
          hasTrips
          aboard={aboard}
          floating={floating}
          accessToken="t"
          onNavigate={onNavigate}
          onClose={onClose}
        />
      </LanguageProvider>
    </QueryClientProvider>,
  );
  return { onClose, onNavigate };
}

describe("VehicleDetailPanel", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("shows the devices to who manages the vehicle, and the last news of a parked GPS (FTW-353)", () => {
    const at = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();
    const parked = {
      status: "parked", kmh: 0, recordedAt: at(46),
      devices: { gps: { on: true, lastAt: at(1) }, phoneGivesLocation: false },
    } as const;
    renderPanel(parked);
    const panel = screen.getByRole("complementary", { name: "Vehicle PBA-1234" });
    expect(within(panel).getByRole("list", { name: "Devices" }).textContent).toContain("Vehicle GPSOn");
    expect(panel.textContent).toContain("1 min ago");
    expect(panel.textContent).not.toContain("46 min ago");

    cleanup();
    renderPanel(parked, "DRIVER");
    expect(screen.queryByRole("list", { name: "Devices" })).toBeNull();
  });

  it("speaks Spanish when the app does, also with the numbers of a vehicle (FTW-315)", () => {
    localStorage.setItem("fleetpulse-language", "es");
    const now = Date.now();
    const ago = (minutes: number) => new Date(now - minutes * 60_000).toISOString();
    renderPanel({ kmh: 42, recordedAt: ago(5), ignition: true, battery: "Sin energía", gpsSignal: "WEAK", movement: { moving: true, since: ago(10) } });
    const panel = screen.getByRole("complementary", { name: "Vehículo PBA-1234" });
    expect(panel.textContent).toContain("hace 5 min · desde hace 10 min");
    expect(within(panel).getByText("Sin energía").closest(".fp-now__card--danger")).not.toBeNull();
    expect(within(panel).getByText("Débil")).toBeTruthy();
    for (const name of ["Ahora", "Hoy", "Compartir", "Historial", "Alertas", "Estadísticas", "Cerrar"]) {
      expect(within(panel).getByRole("button", { name })).toBeTruthy();
    }
    localStorage.removeItem("fleetpulse-language");
  });

  it("shows Watch to the admin and the owner of a vehicle with GPS, in Now", () => {
    const shown = (over: Partial<VehicleRow>, role: Role) => {
      cleanup();
      renderPanel(over, role);
      return screen.queryByRole("switch") !== null;
    };
    expect(shown({}, "DRIVER")).toBe(false);
    expect(shown({ deviceType: "PHONE" }, "ACCOUNT_ADMIN")).toBe(false);
    expect(shown({}, "VEHICLE_OWNER")).toBe(true);
    expect(shown({}, "ACCOUNT_ADMIN")).toBe(true);
  });

  const cards = () => screen.getAllByRole("definition").map((dd) => `${dd.previousElementSibling?.textContent} ${dd.textContent}`);

  it("shows what the vehicle does now", () => {
    renderPanel({ kmh: 43.2, driver: "Luis Mena", ignition: true, battery: "80%", gpsSignal: "GOOD", mobileSignal: "WEAK", recordedAt: new Date().toISOString() });

    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    expect(screen.getByText("Online").closest(".fp-badge--online")?.textContent).toBe("●Online");
    expect(screen.getByText("43").parentElement?.textContent).toBe("43km/hnowLuis Mena");
    expect(cards()).toEqual(["Engine On", "Battery 80%", "GPS Good", "Mobile Weak"]);
  });

  it("says for how long it moves or is stopped", () => {
    const since = new Date(Date.now() - 38 * 60_000).toISOString();
    renderPanel({ recordedAt: new Date().toISOString(), movement: { moving: false, since } });
    expect(screen.getByText("Stopped").className).toContain("fp-badge--online");
    expect(screen.getByText("now · for 38 min")).toBeTruthy();
    cleanup();
    renderPanel({ recordedAt: new Date().toISOString(), movement: { moving: true, since } });
    expect(screen.getByText("now · for 38 min")).toBeTruthy();
    cleanup();
    // The clock of this computer is late.
    renderPanel({ recordedAt: new Date().toISOString(), movement: { moving: true, since: new Date(Date.now() + 60_000).toISOString() } });
    expect(screen.getByText("now · for 0 min")).toBeTruthy();
  });

  it("says how old the data of a vehicle without signal is", () => {
    renderPanel({ status: "offline", kmh: 43, ignition: true });
    expect(screen.getByText("Last position 10/12/26, 10:05 AM")).toBeTruthy();
    expect(screen.getByText("Engine").parentElement?.className).toContain("fp-now__card--none");
  });

  it("shows only the cards that a phone reports, with a dash for a value that did not arrive", () => {
    renderPanel({ deviceType: "PHONE", gpsSignal: "WEAK" });
    expect(cards()).toEqual(["Battery —", "GPS Weak"]);
    expect(screen.getByText("km/h").previousElementSibling?.textContent).toBe("—");
  });

  it.each([
    [{ battery: "No power" }, "Battery", "danger"],
    [{ battery: "15%" }, "Battery", "warning"],
    [{ battery: "16%" }, "Battery", "good"],
    [{ gpsSignal: "NONE" as const }, "GPS", "danger"],
    [{}, "Mobile", "none"],
  ])("gives %o the color of its state", (over, label, tone) => {
    renderPanel(over);
    expect(screen.getByText(label).parentElement?.className).toContain(`fp-now__card--${tone}`);
  });

  it("has the tab Today for the admin and the owner, not for the driver", async () => {
    renderPanel();
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    expect(await screen.findByText("today of PBA-1234")).toBeTruthy();
    expect(screen.queryByText("Engine")).toBeNull();
    cleanup();
    renderPanel({}, "DRIVER");
    expect(screen.queryByRole("button", { name: "Today" })).toBeNull();
    expect(screen.getByText("Engine")).toBeTruthy();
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
    [null, "—"],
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
