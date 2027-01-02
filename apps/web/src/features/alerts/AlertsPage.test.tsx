import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { fetchAlerts, fetchAlertsBetween } from "../../services/alertService";
import { fetchVehicles } from "../../services/vehicleService";
import { LanguageProvider } from "../shared/language";
import type { AlertsMapProps } from "./AlertsMap";
import { AlertsPage } from "./AlertsPage";

vi.mock("../../services/alertService", () => ({ fetchAlerts: vi.fn(), fetchAlertsBetween: vi.fn() }));
vi.mock("../../services/vehicleService", () => ({ fetchVehicles: vi.fn() }));
// jsdom cannot draw Leaflet: the map is tested in AlertsMap.test.tsx.
vi.mock("./AlertsMap", () => ({
  AlertsMap: ({ alerts, selectedId }: AlertsMapProps) => <output aria-label="map">{alerts.map(({ id }) => (id === selectedId ? `[${id}]` : id)).join(" ")}</output>,
}));

const activeAlert: Alert = {
  id: "a1", vehicleId: "v1", type: "OVER_SPEED", value: "82 km/h", startedAt: "2026-10-12T10:00:00Z", closedAt: null,
  lat: -0.2, lon: -78.5, positionAt: "2026-10-12T10:00:00Z",
};
const closedAlert: Alert = {
  id: "a2", vehicleId: "v2", type: "NO_SIGNAL", value: null, startedAt: "2026-10-11T10:00:00Z", closedAt: "2026-10-11T11:00:00Z",
};
const sos: Alert = { id: "s1", vehicleId: "v1", type: "SOS", startedAt: "2026-10-10T10:00:00Z" };
const vehicle: Vehicle = {
  id: "v1", plate: "PBA-1234", type: "TRUCK", model: "Hino", device: { type: "GT06" }, driverName: "Carlos M.", driverPhone: "099 000 0000",
};
const other: Vehicle = { ...vehicle, id: "v2", plate: "PCD-5678", driverName: null, driverPhone: null };

function renderPage({ phone = false, vehicleId = undefined as string | undefined } = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LanguageProvider>
        <AlertsPage accessToken="token" role="ACCOUNT_ADMIN" phone={phone} vehicleId={vehicleId} onNavigate={vi.fn()} onSignIn={vi.fn()} />
      </LanguageProvider>
    </QueryClientProvider>,
  );
}

const rows = () => screen.queryAllByRole("listitem").map((item) => within(item).getByRole("button"));
const map = () => screen.getByRole("status", { name: "map" }).textContent;
const filter = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

describe("AlertsPage", () => {
  beforeEach(() => {
    vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
    vi.mocked(fetchVehicles).mockResolvedValue([vehicle, other]);
    vi.mocked(fetchAlerts).mockImplementation(async (_, active) => (active ? [activeAlert, sos] : [activeAlert, closedAlert, sos]));
  });
  afterEach(() => {
    cleanup();
    localStorage.clear();
    window.history.replaceState(null, "");
    vi.resetAllMocks();
    vi.useRealTimers();
  });

  it("shows the open SOS first, then the other open alerts, and all of them with All", async () => {
    renderPage();
    expect(screen.getByRole("status", { name: "" }).textContent).toBe("Loading alerts…");
    await screen.findByText("Speed limit exceeded", { selector: "strong" });
    expect(rows().map((row) => row.textContent)).toEqual([
      expect.stringMatching(/^Emergency SOS.*PBA-1234.*Open$/),
      expect.stringMatching(/^Speed limit exceeded82 km\/h.*PBA-1234.*Open$/),
    ]);
    expect(fetchAlerts).toHaveBeenCalledWith("token", true);

    fireEvent.click(screen.getByRole("button", { name: "All" }));
    expect((await screen.findByText("No signal", { selector: "strong" })).closest("button")?.textContent).toMatch(/PCD-5678.*Closed$/);
    expect(rows()).toHaveLength(3);
  });

  it("speaks Spanish, also in the detail of an alert", async () => {
    localStorage.setItem("fleetpulse-language", "es");
    vi.mocked(fetchAlerts).mockResolvedValue([{ ...activeAlert, value: "820 m from the route" }, sos]);
    renderPage();
    fireEvent.click(await screen.findByText("Límite de velocidad superado", { selector: "strong" }));
    expect(screen.getByRole("heading", { name: "Emergencia" })).toBeTruthy();
    expect(screen.getByLabelText("Vehículo").textContent).toContain("Todos los vehículos");
    const detail = screen.getByRole("complementary", { name: "Límite de velocidad superado" });
    expect(detail.textContent).toContain("ConductorCarlos M.");
    expect(screen.getAllByText("A 820 m de la ruta")).toHaveLength(2);
    expect(detail.textContent).toContain("Sigue abierta");
    expect(within(detail).getByRole("button", { name: "Ver la ruta" })).toBeTruthy();
  });

  it("filters the list and the map together, and goes back with Clear", async () => {
    renderPage();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    await screen.findByText("No signal", { selector: "strong" });
    filter("Vehicle", "v1");
    expect(rows()).toHaveLength(2);
    filter("Type", "OVER_SPEED");
    expect(rows()).toHaveLength(1);
    expect(map()).toBe("a1");
    filter("Vehicle", "v2");
    expect(screen.getByText("No alerts with these filters.")).toBeTruthy();
    expect(map()).toBe("");
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(rows()).toHaveLength(3);
  });

  it("asks the server for the complete day", async () => {
    vi.mocked(fetchAlertsBetween).mockResolvedValue([closedAlert]);
    renderPage();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    filter("Day", "2026-10-11");
    await screen.findByText("No signal", { selector: "strong" });
    expect(fetchAlertsBetween).toHaveBeenCalledWith("token", "2026-10-11", "2026-10-11");
    expect(rows()).toHaveLength(1);
  });

  it("shows the detail of the chosen alert until Escape", async () => {
    renderPage();
    fireEvent.click((await screen.findByText("Speed limit exceeded", { selector: "strong" })).closest("button")!);
    expect(map()).toBe("[a1] s1");
    const detail = within(screen.getByRole("complementary", { name: "Speed limit exceeded" }));
    expect(detail.getByText("Carlos M.")).toBeTruthy();
    // The focus goes to the detail and comes back to the row, for a person with a keyboard.
    expect(document.activeElement).toBe(detail.getByRole("button", { name: "Close" }));
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("complementary")).toBeNull();
    expect(document.activeElement?.textContent).toContain("Speed limit exceeded");
  });

  it("goes back from the detail to the list with its filters (FTW-325)", async () => {
    renderPage();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    await screen.findByText("No signal", { selector: "strong" });
    filter("Vehicle", "v1");
    filter("Type", "OVER_SPEED");
    fireEvent.click(rows()[0]!);
    expect(map()).toBe("[a1]");
    window.history.back();
    await waitFor(() => expect(map()).toBe("a1"));
    expect(screen.queryByRole("complementary")).toBeNull();
    expect(rows()).toHaveLength(1);
  });

  it("opens with all the alerts of the vehicle that another screen chose", async () => {
    renderPage({ vehicleId: "v2" });
    await screen.findByText("No signal", { selector: "strong" });
    expect(rows()).toHaveLength(1);
  });

  it("has the other filters in one window on a phone", async () => {
    renderPage({ phone: true });
    await screen.findByText("Emergency SOS", { selector: "strong" });
    expect(screen.queryByLabelText("Vehicle")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Filters" }));
    filter("Type", "SOS");
    fireEvent.click(screen.getByRole("button", { name: "Show 1 alert" }));
    expect(rows()).toHaveLength(1);
    expect(screen.getByRole("button", { name: "Filters, 1 in use" })).toBeTruthy();
  });

  it("retries a failed request", async () => {
    vi.mocked(fetchAlerts).mockRejectedValue(new Error("network"));
    renderPage();
    // The query tries again two times before it shows the error.
    expect(await screen.findByText("Could not load alerts.", undefined, { timeout: 5000 })).toBeTruthy();
    vi.mocked(fetchAlerts).mockResolvedValue([activeAlert]);
    fireEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("Speed limit exceeded", { selector: "strong" })).toBeTruthy();
  });

  it("explains a day that the plan does not keep, an expired session and an empty list", async () => {
    vi.mocked(fetchAlertsBetween).mockRejectedValue(new ApiError(403, "HISTORY_OUTSIDE_PLAN"));
    renderPage();
    fireEvent.click(screen.getByRole("button", { name: "All" }));
    filter("Day", "2020-01-01");
    expect(await screen.findByText("This data is no longer available.", undefined, { timeout: 5000 })).toBeTruthy();
    cleanup();

    vi.mocked(fetchAlerts).mockRejectedValue(new ApiError(401, "UNAUTHORIZED"));
    renderPage();
    expect(await screen.findByText("Your session has expired.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Sign in" })).toBeTruthy();
    cleanup();

    vi.mocked(fetchAlerts).mockResolvedValue([]);
    renderPage();
    expect(await screen.findByText("No open alerts.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "See all alerts" }));
    expect(await screen.findByText("No alerts yet.")).toBeTruthy();
  });

  it("uses a readable name for every type and a dash when a plate is unavailable", async () => {
    const types: Alert["type"][] = ["SOS", "OFF_ROUTE", "OVER_SPEED", "LOW_BATTERY", "POWER_CUT", "NO_SIGNAL", "ENGINE_ON"];
    vi.mocked(fetchAlerts).mockResolvedValue(types.map((type) => ({ ...sos, id: type, vehicleId: "missing", type })));
    renderPage();
    for (const label of ["Emergency SOS", "Off route", "Speed limit exceeded", "Low battery", "GPS without power", "No signal", "Engine turned on"]) {
      expect(await screen.findByText(label, { selector: "strong" })).toBeTruthy();
    }
    expect(screen.getAllByText("—")).toHaveLength(types.length);
  });

  it("shows the name of the place that a vehicle entered, without an end", async () => {
    vi.mocked(fetchAlerts).mockResolvedValue([{ ...sos, type: "ZONE_ENTERED", value: "North Warehouse" }]);
    renderPage();
    const name = await screen.findByText("Entered a place", { selector: "strong" });
    const row = name.closest("button")!;
    expect(row.textContent).toContain("North Warehouse");
    expect(row.textContent).not.toContain("Closed");
    fireEvent.click(row);
    const detail = screen.getByRole("complementary", { name: "Entered a place" });
    expect(detail.textContent).toContain("North Warehouse");
    expect(detail.textContent).not.toMatch(/Ended|Closed/);
  });

  it("leaves the heading to the phone shell in the driver app", async () => {
    vi.mocked(fetchAlerts).mockResolvedValue([]);
    renderPage({ phone: true });
    expect(await screen.findByText("No open alerts.")).toBeTruthy();
    expect(screen.queryByRole("heading", { level: 1 })).toBeNull();
  });

  it("refreshes the open alerts every 15 seconds", async () => {
    vi.useFakeTimers();
    renderPage();
    await act(() => vi.advanceTimersByTimeAsync(0));
    await act(() => vi.advanceTimersByTimeAsync(15_000));
    expect(fetchAlerts).toHaveBeenCalledTimes(2);
  });
});
