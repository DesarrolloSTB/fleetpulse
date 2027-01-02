import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PlaceAddress } from "../../services/addressService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleCard } from "./VehicleCard";

const map = vi.hoisted(() => ({
  latLngToContainerPoint: () => ({ x: 400, y: 300 }),
  getContainer: () => ({ getBoundingClientRect: () => ({ top: 0, left: 0, right: 800, bottom: 600 }) }),
}));

vi.mock("react-leaflet", () => ({ useMap: () => map }));

const row: VehicleRow & { position: [number, number] } = {
  id: "v1", plate: "PBA-1234", model: "Hilux", type: "PICKUP", deviceType: "GT06",
  status: "online", speed: "40 km/h", kmh: 40, lastPosition: "10/12/26, 10:05 AM",
  recordedAt: new Date().toISOString(), position: [-1, -78], ignition: true, battery: "87%", movement: { moving: true },
};
const address: PlaceAddress = { street: "Panamericana Sur", area: "Calpi", city: "Riobamba", province: "Chimborazo" };

function show(battery = "87%") {
  return render(<VehicleCard row={{ ...row, battery }} state="normal" address={address} />);
}

describe("VehicleCard", () => {
  afterEach(cleanup);

  it("shows the plate, model and address without speed, engine or date", () => {
    show();
    const card = document.querySelector(".fp-marker__card")!;
    expect(card.textContent).toContain("PBA-1234");
    expect(card.textContent).toContain("Hilux");
    expect(card.textContent).toContain("Panamericana Sur");
    expect(card.textContent).toContain("Calpi, Riobamba, Chimborazo");
    expect(card.textContent).not.toContain("km/h");
    expect(card.textContent).not.toContain("Engine");
    expect(card.textContent).not.toContain("10/12/26, 10:05 AM");
  });

  it("shows the battery only when low or without power", () => {
    show();
    expect(screen.queryByText("Battery")).toBeNull();
    cleanup();
    show("15%");
    expect(document.querySelector(".fp-marker__card")?.textContent).toContain("Battery 15%");
    cleanup();
    show("No power");
    expect(document.querySelector(".fp-marker__card")?.textContent).toContain("Battery No power");
  });
});
