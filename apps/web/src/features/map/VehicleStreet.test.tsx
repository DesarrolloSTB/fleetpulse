import { cleanup, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fetchAddress } from "../../services/addressService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleStreet } from "./VehicleStreet";

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn() }));

let isIntersecting = false;
class TestIntersectionObserver implements IntersectionObserver {
  readonly root = null;
  readonly rootMargin = "";
  readonly scrollMargin = "";
  readonly thresholds: number[] = [];

  constructor(private callback: IntersectionObserverCallback) {}
  observe(target: Element) {
    this.callback([{ isIntersecting, target } as IntersectionObserverEntry], this);
  }
  unobserve() {}
  disconnect() {}
  takeRecords() { return []; }
}

const row: VehicleRow = {
  id: "v1", plate: "PBA-1234", model: "Hilux", type: "PICKUP", deviceType: "GT06",
  status: "online", speed: "40 km/h", lastPosition: "now", position: [-1, -78],
  ignition: true, battery: "80%",
};

function show() {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <VehicleStreet accessToken="t" row={row} />
    </QueryClientProvider>,
  );
}

describe("VehicleStreet", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    isIntersecting = false;
    vi.stubGlobal("IntersectionObserver", TestIntersectionObserver);
  });
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it("does not ask for an off-screen card and shows its model", () => {
    show();
    expect(screen.getByText("Hilux")).toBeTruthy();
    expect(fetchAddress).not.toHaveBeenCalled();
  });

  it("shows the street and city when the card is on screen", async () => {
    isIntersecting = true;
    vi.mocked(fetchAddress).mockResolvedValue({ street: "Panamericana Sur", city: "Riobamba" });
    show();
    expect(await screen.findByText("Panamericana Sur, Riobamba")).toBeTruthy();
  });
});
