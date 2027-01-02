import { cleanup, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fetchAddress } from "../../services/addressService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { VehicleAddress } from "./VehicleAddress";

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn() }));

const row: VehicleRow = {
  id: "v1", plate: "PBA-1234", model: "Hilux", type: "PICKUP", deviceType: "GT06",
  status: "online", speed: "40 km/h", lastPosition: "now", position: [-1, -78],
  ignition: true, battery: "80%",
};

function show() {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <VehicleAddress accessToken="t" row={row} />
    </QueryClientProvider>,
  );
}

describe("VehicleAddress", () => {
  beforeEach(() => vi.clearAllMocks());
  afterEach(() => cleanup());

  it("shows the street and its area", async () => {
    vi.mocked(fetchAddress).mockResolvedValue({ street: "Panamericana Sur", area: "Calpi", city: "Riobamba", province: "Chimborazo" });
    show();
    expect(await screen.findByText("Panamericana Sur")).toBeTruthy();
    expect(screen.getByText("Calpi, Riobamba, Chimborazo")).toBeTruthy();
  });

  it("shows nothing without an address", async () => {
    vi.mocked(fetchAddress).mockResolvedValue({});
    const { container } = show();
    await vi.waitFor(() => expect(fetchAddress).toHaveBeenCalledOnce());
    expect(container.querySelector(".fp-address")).toBeNull();
  });
});
