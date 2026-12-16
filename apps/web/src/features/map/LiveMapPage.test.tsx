import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Role } from "../../auth/useSession";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { LiveMapPage } from "./LiveMapPage";

// jsdom cannot draw Leaflet: the map is tested in LiveMapView.test.tsx.
vi.mock("./LiveMapView", () => ({
  LiveMapView: ({ rows, onSelect }: { rows: VehicleRow[]; onSelect: (id: string) => void }) => (
    <div>
      {rows.map((row) => (
        <button key={row.id} type="button" onClick={() => onSelect(row.id)}>
          {`marker ${row.plate}`}
        </button>
      ))}
    </div>
  ),
}));

const row = (id: string, plate: string, status: VehicleRow["status"]): VehicleRow => ({
  id,
  plate,
  model: "Toyota Hilux",
  deviceType: "COBAN",
  status,
  speed: "43 km/h",
  lastPosition: "10/12/26, 10:05 AM",
  position: [-2.19, -79.88],
  ignition: null,
});

const rows = [row("1", "PBA-1234", "online"), row("2", "PBB-5678", "offline"), row("3", "PCC-90", "no-data")];

function renderPage(role: Role | null = "ACCOUNT_ADMIN") {
  render(
    <LiveMapPage state="ready" rows={rows} connected role={role} onRetry={vi.fn()} onSignIn={vi.fn()} />,
  );
}

const list = () => screen.getByRole("complementary", { name: "Vehicle list" });
const cards = () => within(list()).queryAllByRole("listitem").map((item) => item.textContent);
const plates = () => cards().map((text) => text?.match(/^[A-Z]{3}-\d+/)?.[0]);
const card = (plate: string) => within(list()).getByRole("button", { name: new RegExp(plate) });

describe("LiveMapPage", () => {
  afterEach(cleanup);

  it("opens the panel of the vehicle whose card is clicked", () => {
    renderPage();

    fireEvent.click(card("PBA-1234"));

    expect(screen.getByRole("heading", { name: "PBA-1234" })).toBeTruthy();
    expect(card("PBA-1234").getAttribute("aria-pressed")).toBe("true");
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

  it("filters the list by plate", () => {
    renderPage();

    fireEvent.change(screen.getByRole("searchbox", { name: "Search by plate" }), { target: { value: "pbb" } });

    expect(plates()).toEqual(["PBB-5678"]);
  });

  it("filters the list by signal", () => {
    renderPage();

    fireEvent.click(within(list()).getByRole("button", { name: "Online" }));
    expect(plates()).toEqual(["PBA-1234"]);

    fireEvent.click(within(list()).getByRole("button", { name: "No signal" }));
    expect(plates()).toEqual(["PBB-5678", "PCC-90"]);
  });

  it("hides History and Statistics from a driver", () => {
    renderPage("DRIVER");

    fireEvent.click(card("PBA-1234"));

    expect(screen.queryByRole("button", { name: "History" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Statistics" })).toBeNull();
  });
});
