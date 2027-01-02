import type { ReactNode } from "react";
import { act, cleanup, renderHook, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fetchAddress, type PlaceAddress } from "../../services/addressService";
import type { VehicleRow } from "../vehicles/vehicleRow";
import { useVehicleAddress } from "./useVehicleAddress";

vi.mock("../../services/addressService", () => ({ fetchAddress: vi.fn() }));

const address: PlaceAddress = { street: "Panamericana Sur", city: "Riobamba" };
const row: VehicleRow = {
  id: "v1", plate: "PBA-1234", model: "Hilux", type: "PICKUP", deviceType: "GT06",
  status: "online", speed: "40 km/h", lastPosition: "now", position: [-1, -78],
  ignition: true, battery: "80%",
};

function setup(client = new QueryClient({ defaultOptions: { queries: { retry: false } } })) {
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  return { client, wrapper };
}

describe("useVehicleAddress", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(fetchAddress).mockResolvedValue(address);
  });
  afterEach(() => cleanup());

  it("asks once for the vehicle's address", async () => {
    const { wrapper } = setup();
    const hook = renderHook(() => useVehicleAddress("t", row), { wrapper });
    await waitFor(() => expect(hook.result.current).toEqual(address));
    expect(fetchAddress).toHaveBeenCalledOnce();
  });

  it("does not ask again after the vehicle moves 50 m", async () => {
    const { wrapper } = setup();
    const hook = renderHook(({ vehicle }) => useVehicleAddress("t", vehicle), { wrapper, initialProps: { vehicle: row } });
    await waitFor(() => expect(hook.result.current).toEqual(address));
    act(() => hook.rerender({ vehicle: { ...row, position: [-0.99955, -78] } }));
    expect(fetchAddress).toHaveBeenCalledOnce();
  });

  it("asks again after 150 m and keeps the old address while waiting", async () => {
    vi.mocked(fetchAddress)
      .mockResolvedValueOnce(address)
      .mockImplementationOnce(() => new Promise<PlaceAddress>(() => {}));
    const { wrapper } = setup();
    const hook = renderHook(({ vehicle }) => useVehicleAddress("t", vehicle), { wrapper, initialProps: { vehicle: row } });
    await waitFor(() => expect(hook.result.current).toEqual(address));
    act(() => hook.rerender({ vehicle: { ...row, position: [-0.99865, -78] } }));
    await waitFor(() => expect(fetchAddress).toHaveBeenCalledTimes(2));
    expect(hook.result.current).toEqual(address);
  });

  it("shares one request between two hooks of the same vehicle", async () => {
    const { client, wrapper } = setup();
    const first = renderHook(() => useVehicleAddress("t", row), { wrapper });
    const second = renderHook(() => useVehicleAddress("t", row), { wrapper });
    await waitFor(() => expect(first.result.current).toEqual(address));
    expect(second.result.current).toEqual(address);
    expect(fetchAddress).toHaveBeenCalledOnce();
    client.clear();
  });

  it("does not ask when disabled", () => {
    const { wrapper } = setup();
    renderHook(() => useVehicleAddress("t", row, 100, false), { wrapper });
    expect(fetchAddress).not.toHaveBeenCalled();
  });

  it("returns no address when farther than 2 km or when the request fails", async () => {
    const { wrapper } = setup();
    const distant = renderHook(({ vehicle }) => useVehicleAddress("t", vehicle), { wrapper, initialProps: { vehicle: row } });
    await waitFor(() => expect(distant.result.current).toEqual(address));
    act(() => distant.rerender({ vehicle: { ...row, position: [-0.97, -78] } }));
    expect(distant.result.current).toBeUndefined();

    cleanup();
    vi.clearAllMocks();
    const failing = setup();
    vi.mocked(fetchAddress).mockRejectedValueOnce(new Error("offline"));
    const failed = renderHook(() => useVehicleAddress("t", { ...row, id: "v2" }), { wrapper: failing.wrapper });
    await waitFor(() => expect(fetchAddress).toHaveBeenCalledOnce());
    expect(failed.result.current).toBeUndefined();
  });
});
