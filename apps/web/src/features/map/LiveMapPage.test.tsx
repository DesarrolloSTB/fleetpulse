import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Alert } from "../../model/alert";
import type { Role } from "../../model/user";
import { fetchAlerts } from "../../services/alertService";
import { fetchShareLinks } from "../../services/shareLinkService";
import { fetchTripLines, fetchTrips } from "../../services/tripService";
import { active } from "../trips/tripFixtures";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapPage } from "./LiveMapPage";

vi.mock("../../services/shareLinkService", () => ({
  fetchShareLinks: vi.fn(),
  createShareLink: vi.fn(),
  revokeShareLink: vi.fn(),
}));

vi.mock("../../services/alertService", () => ({ fetchAlerts: vi.fn(() => Promise.resolve([])) }));

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn(() => new Promise(() => {})) }));

vi.mock("../../services/tripService", () => ({ fetchTrips: vi.fn(() => Promise.resolve([])), fetchTripLines: vi.fn(() => Promise.resolve([])) }));

// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("./LiveMapView", () => ({
  LiveMapView: ({ rows, onSelect, route }: { rows: VehicleRow[]; onSelect: (id: string) => void; route?: unknown[] }) => (
    <div>
      <p>{route ? "with a route" : "without a route"}</p>
      {rows.map((row) => (
        <button key={row.id} type="button" onClick={() => onSelect(row.id)}>
          {`marker ${row.plate}`}
        </button>
      ))}
    </div>
  ),
}));

let phone = false;
vi.stubGlobal("matchMedia", () => ({ matches: phone, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
vi.stubGlobal("IntersectionObserver", class {
  constructor(_callback: IntersectionObserverCallback) {}
  observe() {}
  disconnect() {}
});

const row = (id: string, plate: string, status: VehicleRow["status"]): VehicleRow => ({
  id,
  plate,
  model: "Toyota Hilux",
  type: "PICKUP",
  deviceType: "GT06",
  status,
  speed: "43 km/h",
  lastPosition: "10/12/26, 10:05 AM",
  position: [-2.19, -79.88],
  ignition: null,
  battery: "—",
});

const rows = [row("1", "PBA-1234", "online"), row("2", "PBB-5678", "offline"), row("3", "PCC-90", "no-data"), row("4", "PDD-12", "parked"),
  { ...row("5", "PEE-15", "stopped"), stoppedAt: "10/12/26, 11:00 AM" }];

function renderPage(role: Role | null = "ACCOUNT_ADMIN", query = "", hasTrips = true, initialId?: string) {
  vi.mocked(fetchShareLinks).mockResolvedValue([]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <LiveMapPage
        state="ready"
        rows={rows}
        connected
        role={role}
        canShare={{ customer: true, personal: true }}
        hasTrips={hasTrips}
        aboard={false}
        accessToken="t"
        query={query}
        initialId={initialId}
        onNavigate={vi.fn()}
        onRetry={vi.fn()}
        onSignIn={vi.fn()}
      />
    </QueryClientProvider>,
  );
}

const list = () => screen.getByRole("complementary", { name: "Vehicle list" });
const cards = () => within(list()).queryAllByRole("listitem").map((item) => item.textContent);
const plates = () => cards().map((text) => text?.match(/^[A-Z]{3}-\d+/)?.[0]);
const card = (plate: string) => within(list()).getByRole("button", { name: new RegExp(plate) });

describe("LiveMapPage", () => {
  afterEach(() => {
    cleanup();
    localStorage.clear();
    window.history.replaceState(null, "");
  });

  it("hides the list with its filter, and remembers it (FTW-248)", () => {
    renderPage();
    fireEvent.change(screen.getByLabelText("Signal filter"), { target: { value: "parked" } });
    expect(screen.queryByText("marker PBA-1234")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Vehicle list" }));
    expect(screen.queryByRole("complementary", { name: "Vehicle list" })).toBeNull();
    fireEvent.click(screen.getByText("marker PBA-1234"));
    expect(screen.getByRole("complementary", { name: "Vehicle PBA-1234" })).toBeTruthy();

    cleanup();
    renderPage();
    const button = screen.getByRole("button", { name: "Vehicle list" });
    expect(button.getAttribute("aria-expanded")).toBe("false");
    fireEvent.click(button);
    expect(cards()).toHaveLength(rows.length);
  });

  it("puts the vehicle with an open SOS first, in red, also when a filter would hide it (FTW-187)", async () => {
    vi.mocked(fetchAlerts).mockResolvedValueOnce([{ id: "a1", vehicleId: "4", type: "SOS", startedAt: "2026-12-26T10:00:00Z" } as Alert]);
    renderPage();
    await waitFor(() => expect(plates()[0]).toBe("PDD-12"));
    expect(card("PDD-12").querySelector(".fp-map-state--sos")?.textContent).toContain("SOS");
    expect(card("PBA-1234").querySelector(".fp-map-state--sos")).toBeNull();
    fireEvent.change(screen.getByLabelText("Signal filter"), { target: { value: "online" } });
    expect(plates()).toEqual(["PDD-12", "PBA-1234"]);
  });

  it("opens the panel of the vehicle whose card is clicked", () => {
    renderPage();

    fireEvent.click(card("PBA-1234"));

    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    expect(card("PBA-1234").getAttribute("aria-pressed")).toBe("true");
  });

  it("opens with the vehicle of the notification of an SOS (FTW-120)", () => {
    renderPage("ACCOUNT_ADMIN", "", true, "1");
    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
  });

  it("opens the panel of the vehicle whose marker is clicked", () => {
    renderPage();

    fireEvent.click(screen.getByRole("button", { name: "marker PBB-5678" }));

    expect(screen.getByRole("heading", { name: "PBB-5678" })).toBeTruthy();
  });

  it("clears the selection with Escape and with the close button", () => {
    renderPage();

    fireEvent.click(card("PBA-1234"));
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("heading", { name: "PBA-1234" })).toBeNull();

    fireEvent.click(card("PBA-1234"));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("heading", { name: "PBA-1234" })).toBeNull();
  });

  it("closes the panel with Back, and the map stays (FTW-325)", async () => {
    renderPage();
    fireEvent.click(card("PBA-1234"));
    // Another vehicle uses the same entry.
    fireEvent.click(card("PBB-5678"));
    window.history.back();
    await waitFor(() => expect(screen.queryByRole("heading", { name: "PBB-5678" })).toBeNull());
    expect(plates()).toHaveLength(rows.length);
    expect(window.history.state).toBeNull();
  });

  it.each([
    ["Close", () => fireEvent.click(screen.getByRole("button", { name: "Close" }))],
    ["Escape", () => fireEvent.keyDown(document, { key: "Escape" })],
  ])("leaves no entry in the history after %s (FTW-325)", async (_, close) => {
    renderPage();
    fireEvent.click(card("PBA-1234"));
    expect(window.history.state).toEqual({ panel: true });
    close();
    await waitFor(() => expect(window.history.state).toBeNull());
  });

  it("adds no entry to the history without a panel (FTW-325)", () => {
    const entries = window.history.length;
    renderPage();
    expect(window.history.length).toBe(entries);
    expect(window.history.state).toBeNull();
  });

  it("keeps the panel when Escape closes a window over it", () => {
    renderPage();
    fireEvent.click(card("PBA-1234"));
    const dialog = document.body.appendChild(document.createElement("dialog"));
    dialog.showModal();

    fireEvent.keyDown(document, { key: "Escape" });
    dialog.remove();

    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
  });

  it("filters the list by plate", () => {
    renderPage("ACCOUNT_ADMIN", " pbb");

    expect(plates()).toEqual(["PBB-5678"]);
  });

  it("filters the list by signal", () => {
    renderPage();

    const filter = within(list()).getByRole("combobox", { name: "Signal filter" });
    fireEvent.change(filter, { target: { value: "online" } });
    expect(plates()).toEqual(["PBA-1234"]);

    fireEvent.change(filter, { target: { value: "no-signal" } });
    expect(plates()).toEqual(["PBB-5678", "PCC-90"]);

    fireEvent.change(filter, { target: { value: "parked" } });
    expect(plates()).toEqual(["PDD-12"]);

    fireEvent.change(filter, { target: { value: "stopped" } });
    expect(plates()).toEqual(["PEE-15"]);
    fireEvent.click(card("PEE-15"));
    const panel = within(screen.getByRole("complementary", { name: "Vehicle PEE-15" }));
    expect(panel.getByText("Tracking stopped 10/12/26, 11:00 AM")).toBeTruthy();
  });

  it("hides History and Statistics from a driver", () => {
    renderPage("DRIVER");

    fireEvent.click(card("PBA-1234"));

    expect(screen.queryByRole("button", { name: "History" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Statistics" })).toBeNull();
  });

  it("shows the list of a phone, and then the vehicle, in the card over the map (FTW-328)", () => {
    phone = true;
    renderPage();
    fireEvent.click(within(screen.getByRole("region", { name: "Vehicle list" })).getByText("PBA-1234"));
    const card = screen.getByRole("region", { name: "Vehicle" });
    expect(within(card).getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    expect(within(card).queryByText("PBB-5678")).toBeNull();

    fireEvent.click(within(card).getByRole("button", { name: "Close" }));
    expect(within(screen.getByRole("region", { name: "Vehicle list" })).getByText("PBB-5678")).toBeTruthy();
    phone = false;
  });

  it("shows the route of the selected vehicle, and what is left of its trip (FTW-333)", async () => {
    vi.mocked(fetchTrips).mockResolvedValue([{ ...active, vehicleId: "1" }]);
    vi.mocked(fetchTripLines).mockResolvedValue([{ tripRouteId: "leg1", geometry: { type: "LineString", coordinates: [[-79.88, -1.19], [-79.88, -2.19], [-79.88, -3.19]] } }]);
    renderPage();
    expect(await screen.findByText("Guayaquil")).toBeTruthy();
    expect(await screen.findByText("50 %")).toBeTruthy();
    expect(screen.getByText("without a route")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "marker PBA-1234" }));
    expect(screen.getByText("with a route")).toBeTruthy();
    const trip = within(screen.getByRole("region", { name: "Trip" }));
    expect(trip.getByText("Guayaquil", { selector: "b span" })).toBeTruthy();
    expect(trip.getByText("111 km left")).toBeTruthy();
    expect(trip.getByText(/^Next:/).textContent).toBe("Next: Quito to Guayaquil");

    // Another vehicle has no trip.
    fireEvent.click(screen.getByRole("button", { name: "marker PDD-12" }));
    expect(screen.getByText("without a route")).toBeTruthy();
    expect(screen.queryByRole("region", { name: "Trip" })).toBeNull();
  });

  it("asks for no trips when the plan has none", () => {
    vi.mocked(fetchTrips).mockClear();
    renderPage("ACCOUNT_ADMIN", "", false);
    expect(plates().length).toBe(rows.length);
    expect(fetchTrips).not.toHaveBeenCalled();
  });
});
