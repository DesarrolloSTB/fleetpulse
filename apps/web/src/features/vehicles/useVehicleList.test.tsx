import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { act, renderHook, waitFor } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import type { Vehicle } from "../../model/vehicle";
import { ApiError } from "../../services/apiClient";
import { fetchVehicles } from "../../services/vehicleService";
import { useVehicleList } from "./useVehicleList";

vi.mock("../../services/vehicleService", () => ({ fetchVehicles: vi.fn() }));
const fetchMock = vi.mocked(fetchVehicles);

let activeClient: QueryClient | undefined;
let unmountHook: (() => void) | undefined;

function renderList(token: string | null = "t") {
  const client = new QueryClient({ defaultOptions: { queries: { retryDelay: 0, gcTime: 0 } } });
  activeClient = client;
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const rendered = renderHook(() => useVehicleList(token), { wrapper });
  unmountHook = rendered.unmount;
  return rendered.result;
}

describe("useVehicleList", () => {
  // Unmount the hook, cancel/clear the QueryClient, and flush react-query's
  // batched notify (setTimeout) while jsdom is still alive.
  afterEach(async () => {
    unmountHook?.();
    unmountHook = undefined;
    if (activeClient) {
      await activeClient.cancelQueries();
      activeClient.clear();
      activeClient = undefined;
    }
    await new Promise((resolve) => setTimeout(resolve, 0));
  });

  it("stays loading and does not fetch without a token", () => {
    fetchMock.mockClear();
    expect(renderList(null).current.state).toBe("loading");
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("returns the rows when the API answers", async () => {
    fetchMock.mockResolvedValue([{ id: "1", plate: "PBA-1234", type: "PICKUP", model: "Hilux", device: { imei: "1", type: "GT06" } }]);
    const result = renderList();
    await waitFor(() => expect(result.current.state).toBe("ready"));
    expect(result.current.rows[0]!.plate).toBe("PBA-1234");
  });

  it("is empty when the API returns no vehicles", async () => {
    fetchMock.mockResolvedValue([]);
    const result = renderList();
    await waitFor(() => expect(result.current.state).toBe("empty"));
  });

  it("is unauthorized on a 401 and does not retry it", async () => {
    fetchMock.mockReset().mockRejectedValue(new ApiError(401));
    const result = renderList();
    await waitFor(() => expect(result.current.state).toBe("unauthorized"));
    expect(fetchMock).toHaveBeenCalledOnce();
  });

  it("is error on other failures and can retry", async () => {
    fetchMock.mockReset().mockRejectedValue(new ApiError(500));
    const result = renderList();
    await waitFor(() => expect(result.current.state).toBe("error"));
    expect(fetchMock).toHaveBeenCalledTimes(3);
    result.current.retry();
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(6));
  });

  it("keeps the vehicles on screen when a later refetch fails", async () => {
    fetchMock.mockReset().mockResolvedValueOnce([{ id: "1", plate: "PBA-1234", type: "PICKUP", model: "Hilux", device: { imei: "1", type: "GT06" } }]);
    const result = renderList();
    await waitFor(() => expect(result.current.state).toBe("ready"));
    fetchMock.mockRejectedValue(new ApiError(500));
    result.current.retry();
    await waitFor(() => expect(activeClient?.getQueryState(["vehicles"])?.status).toBe("error"));
    expect(result.current.state).toBe("ready");
    expect(result.current.rows).toHaveLength(1);
  });

  it("keeps the row object of a vehicle that did not change", async () => {
    const vehicles: Vehicle[] = [
      { id: "1", plate: "PBA-1234", type: "PICKUP", model: "Hilux", device: { imei: "1", type: "GT06" } },
      { id: "2", plate: "PBB-5678", type: "PICKUP", model: "Hilux", device: { imei: "2", type: "GT06" } },
    ];
    fetchMock.mockReset().mockResolvedValue(vehicles);
    const result = renderList();
    await waitFor(() => expect(result.current.state).toBe("ready"));
    const unchanged = result.current.rows[0];

    act(() => activeClient?.setQueryData(["vehicles"], [
      vehicles[0],
      { ...vehicles[1], live: { lat: -2, lon: -78, recordedAt: "2026-12-10T10:00:00Z" } },
    ]));

    await waitFor(() => expect(result.current.rows[1]?.lastPosition).not.toBe("Never reported"));
    expect(result.current.rows[0]).toBe(unchanged);
  });
});
