import type { ReactNode } from "react";
import { act, cleanup, renderHook } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Vehicle } from "../../model/vehicle";
import { setApiBaseUrl } from "../../services/apiClient";
import { POLL_MILLIS, useLivePositions } from "./useLivePositions";

type Listener = (frame: { body: string }) => void;
const stomp = vi.hoisted(() => ({ config: {} as Record<string, unknown>, connectOnActivate: true, listeners: new Map<string, Listener>() }));

vi.mock("@stomp/stompjs", () => ({
  Client: class {
    constructor(config: Record<string, unknown>) {
      stomp.config = config;
    }
    activate() {
      if (stomp.connectOnActivate) (stomp.config.onConnect as () => void)();
    }
    subscribe(topic: string, listener: Listener) {
      stomp.listeners.set(topic, listener);
    }
    deactivate() {}
  },
}));

const ID = "7f1c2b9e-0000-4000-8000-000000000001";
const vehicle: Vehicle = {
  id: ID,
  plate: "PBA-1234",
  model: "Toyota Hilux",
  device: { imei: "359710045678901", type: "OSMAND", ownership: "BOUGHT" },
  live: { lat: 0, lon: 0, online: false, status: "NO_SIGNAL", recordedAt: "2026-12-10T10:00:00Z", ignition: true },
};

function setup() {
  setApiBaseUrl("http://localhost:8081/api");
  const queryClient = new QueryClient();
  queryClient.setQueryData(["vehicles"], [vehicle]);
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
  const hook = renderHook(() => useLivePositions("token-123", [ID]), { wrapper });
  return { queryClient, hook };
}

describe("useLivePositions", () => {
  afterEach(() => {
    cleanup();
    stomp.connectOnActivate = true;
    stomp.listeners.clear();
    vi.useRealTimers();
  });

  it("connects to /ws with the token and moves the vehicle on each message", () => {
    const { queryClient, hook } = setup();

    expect(stomp.config).toMatchObject({ brokerURL: "ws://localhost:8081/ws", connectHeaders: { Authorization: "Bearer token-123" } });
    expect(hook.result.current).toBe(true);

    const message = { vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: -0.22, lng: -78.49, speed: 40, online: true };
    act(() => stomp.listeners.get(`/topic/vehicle.${ID}.position`)!({ body: JSON.stringify(message) }));

    expect(queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live).toEqual({
      lat: -0.22,
      lon: -78.49,
      speed: 40,
      online: true,
      status: "ONLINE",
      recordedAt: "2026-12-10T10:05:00Z",
      // The message has no ignition: the engine state the vehicle already had is kept.
      ignition: true,
    });
  });

  it("parks the vehicle when the message says the engine is off", () => {
    const { queryClient, hook } = setup();

    const message = { vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: 0, lng: 0, ignition: false };
    act(() => stomp.listeners.get(`/topic/vehicle.${ID}.position`)!({ body: JSON.stringify(message) }));

    expect(hook.result.current).toBe(true);
    expect(queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live).toMatchObject({ ignition: false, status: "PARKED" });
  });

  it("keeps the status when a late position arrives", () => {
    const { queryClient } = setup();

    const message = { vehicleId: ID, time: "2026-12-10T09:00:00Z", lat: 1, lng: 1, online: false };
    act(() => stomp.listeners.get(`/topic/vehicle.${ID}.position`)!({ body: JSON.stringify(message) }));

    expect(queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live).toMatchObject({ lat: 1, status: "NO_SIGNAL" });
  });

  it.each([true, false])("polls the vehicle list with the socket connected: %s", (connected) => {
    vi.useFakeTimers();
    stomp.connectOnActivate = connected;
    const { queryClient, hook } = setup();
    const invalidate = vi.spyOn(queryClient, "invalidateQueries");

    expect(hook.result.current).toBe(connected);
    vi.advanceTimersByTime(POLL_MILLIS);

    expect(invalidate).toHaveBeenCalledWith({ queryKey: ["vehicles"] });
  });
});
