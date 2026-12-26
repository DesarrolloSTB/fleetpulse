import type { ReactNode } from "react";
import { act, cleanup, renderHook } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Vehicle } from "../../model/vehicle";
import { setApiBaseUrl } from "../../services/apiClient";
import { POLL_MILLIS, useLivePositions } from "./useLivePositions";

type Listener = (frame: { body: string }) => void;
const stomp = vi.hoisted(() => ({ config: {} as Record<string, unknown>, created: 0, client: {} as { connectHeaders?: object }, connectOnActivate: true, listeners: new Map<string, Listener>() }));
const frames = vi.hoisted(() => ({ pending: new Map<number, FrameRequestCallback>(), nextId: 1, cancelled: 0 }));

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

const position = (message: object) =>
  act(() => stomp.listeners.get(`/topic/vehicle.${ID}.position`)!({ body: JSON.stringify(message) }));

const runFrame = () => {
  const callbacks = [...frames.pending.values()];
  frames.pending.clear();
  act(() => callbacks.forEach((callback) => callback(0)));
};

describe("useLivePositions", () => {
  beforeEach(() => {
    frames.pending.clear();
    frames.nextId = 1;
    frames.cancelled = 0;
    vi.stubGlobal("requestAnimationFrame", (callback: FrameRequestCallback) => {
      const id = frames.nextId++;
      frames.pending.set(id, callback);
      return id;
    });
    vi.stubGlobal("cancelAnimationFrame", (id: number) => {
      frames.pending.delete(id);
      frames.cancelled += 1;
    });
  });

  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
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
    position(message);
    runFrame();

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

  it("keeps the battery, the signals and the movement until a message brings new ones", () => {
    const { queryClient } = setup();
    const live = () => queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live;

    position({ vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: 0, lng: 0, battery: 60, powered: false, gpsSignal: "WEAK", mobileSignal: "GOOD", movement: { moving: true, since: "2026-12-10T10:00:00Z" } });
    runFrame();
    position({ vehicleId: ID, time: "2026-12-10T10:05:10Z", lat: 0, lng: 0 });
    runFrame();
    expect(live()).toMatchObject({ battery: 60, powered: false, gpsSignal: "WEAK", mobileSignal: "GOOD", movement: { moving: true } });

    position({ vehicleId: ID, time: "2026-12-10T10:05:10Z", lat: 0, lng: 0, battery: 80, powered: true });
    runFrame();
    expect(live()).toMatchObject({ battery: 80, powered: true });
  });

  it("parks the vehicle when the message says the engine is off", () => {
    const { queryClient, hook } = setup();

    const message = { vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: 0, lng: 0, ignition: false };
    position(message);
    runFrame();

    expect(hook.result.current).toBe(true);
    expect(queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live).toMatchObject({ ignition: false, status: "PARKED" });
  });

  it("shows a vehicle on a tow truck as online (FTW-313)", () => {
    const { queryClient } = setup();
    position({ vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: 0, lng: 0, ignition: false, movement: { moving: true, since: "2026-12-10T10:04:00Z" } });
    runFrame();
    expect(queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live?.status).toBe("ONLINE");
  });

  it("keeps the status when a late position arrives", () => {
    const { queryClient } = setup();

    const message = { vehicleId: ID, time: "2026-12-10T09:00:00Z", lat: 1, lng: 1, online: false };
    position(message);
    runFrame();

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
    position(message);
    runFrame();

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

  it("writes once per frame with the last message of each vehicle", () => {
    const { queryClient } = setup();
    const write = vi.spyOn(queryClient, "setQueryData");

    position({ vehicleId: ID, time: "2026-12-10T10:01:00Z", lat: 1, lng: 1 });
    position({ vehicleId: ID, time: "2026-12-10T10:02:00Z", lat: 2, lng: 2 });
    position({ vehicleId: ID, time: "2026-12-10T10:03:00Z", lat: 3, lng: 3, speed: 33 });
    expect(write).not.toHaveBeenCalled();

    runFrame();

    expect(write).toHaveBeenCalledTimes(1);
    expect(queryClient.getQueryData<Vehicle[]>(["vehicles"])?.[0]?.live).toMatchObject({
      lat: 3,
      lon: 3,
      speed: 33,
      recordedAt: "2026-12-10T10:03:00Z",
    });
  });

  it("cancels the pending frame on unmount", () => {
    const { queryClient, hook } = setup();
    const write = vi.spyOn(queryClient, "setQueryData");
    position({ vehicleId: ID, time: "2026-12-10T10:05:00Z", lat: 1, lng: 1 });

    hook.unmount();
    runFrame();

    expect(frames.cancelled).toBe(1);
    expect(write).not.toHaveBeenCalled();
  });
});
