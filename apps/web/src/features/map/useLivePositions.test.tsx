import type { ReactNode } from "react";
import { act, cleanup, renderHook } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Vehicle } from "../../model/vehicle";
import { setApiBaseUrl } from "../../services/apiClient";
import { POLL_MILLIS, useLivePositions } from "./useLivePositions";

type Listener = (frame: { body: string }) => void;
const stomp = vi.hoisted(() => ({ config: {} as Record<string, unknown>, created: 0, client: {} as { connectHeaders?: object }, connectOnActivate: true, listeners: new Map<string, Listener>() }));

vi.mock("@stomp/stompjs", () => ({
  Client: class {
    connectHeaders?: object;
    constructor(config: Record<string, unknown>) {
      stomp.config = config;
      stomp.created += 1;
      stomp.client = this;
    }
    activate() {
      (stomp.config.beforeConnect as () => void)();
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
  type: "TRUCK",
  device: { imei: "359710045678901", type: "OSMAND" },
  live: { lat: 0, lon: 0, online: false, status: "NO_SIGNAL", recordedAt: "2026-12-10T10:00:00Z", ignition: true },
};

function setup() {
  setApiBaseUrl("http://localhost:8081/api");
  const queryClient = new QueryClient();
  queryClient.setQueryData(["vehicles"], [vehicle]);
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
  const hook = renderHook(({ token }) => useLivePositions(token, [ID]), { wrapper, initialProps: { token: "token-123" } });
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

    expect(stomp.config).toMatchObject({ brokerURL: "ws://localhost:8081/ws" });
    expect(stomp.client.connectHeaders).toEqual({ Authorization: "Bearer token-123" });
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

  it("keeps the socket when the token is renewed and reconnects with the new one", () => {
    const { hook } = setup();
    const created = stomp.created;

    hook.rerender({ token: "token-456" });
    expect(stomp.created).toBe(created);
    expect(hook.result.current).toBe(true);

    (stomp.config.beforeConnect as () => void)();
    expect(stomp.client.connectHeaders).toEqual({ Authorization: "Bearer token-456" });
  });

  it("keeps the battery until a message brings a new one", () => {
    const { queryClient } = setup();
    const live = () => queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live;

    position({ vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: 0, lng: 0, battery: 60, powered: false });
    runFrame();
    position({ vehicleId: ID, time: "2026-12-10T10:05:10Z", lat: 0, lng: 0 });
    runFrame();
    expect(live()).toMatchObject({ battery: 60, powered: false });

    position({ vehicleId: ID, time: "2026-12-10T10:05:10Z", lat: 0, lng: 0, battery: 80, powered: true });
    runFrame();
    expect(live()).toMatchObject({ battery: 80, powered: true });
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

  it.each([
    ["older", "2026-12-10T10:04:59Z", "TRACKING_STOPPED"],
    ["equal", "2026-12-10T10:05:00Z", "TRACKING_STOPPED"],
    ["newer", "2026-12-10T10:05:01Z", "ONLINE"],
  ])("sets the right status when an %s position arrives after the stop", (_, time, status) => {
    const { queryClient } = setup();
    const stoppedAt = "2026-12-10T10:05:00Z";
    queryClient.setQueryData(["vehicles"], [{ ...vehicle, live: { ...vehicle.live, status: "TRACKING_STOPPED", stoppedAt } }]);

    const message = { vehicleId: ID, time, lat: 1, lng: 1, online: true };
    act(() => stomp.listeners.get(`/topic/vehicle.${ID}.position`)!({ body: JSON.stringify(message) }));

    const live = queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live;
    expect(live?.status).toBe(status);
    expect(live?.stoppedAt).toBe(status === "ONLINE" ? undefined : stoppedAt);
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
