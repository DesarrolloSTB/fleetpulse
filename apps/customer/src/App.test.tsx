import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import type { DivIcon } from "leaflet";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { App, POLL_MS } from "./App";
import { STREET_MS } from "./streets";

const map = vi.hoisted(() => ({
  panTo: vi.fn(),
  drag: () => {},
  getContainer: () => document.body,
  getPane: () => undefined,
  invalidateSize: () => {},
}));

// jsdom cannot draw Leaflet layers: the map pieces only render their children here.
vi.mock("react-leaflet", () => {
  const Box = ({ children }: { children?: ReactNode }) => <div>{children}</div>;
  const Polyline = ({ positions }: { positions: [number, number][] }) => (
    <div data-testid="route">{positions.map(([lat, lon]) => `${lat},${lon}`).join(" ")}</div>
  );
  return {
    MapContainer: Box,
    CircleMarker: ({ center }: { center: [number, number] }) => <div data-testid="destination">{center.join()}</div>,
    Marker: ({ icon, alt }: { icon: DivIcon; alt: string }) => <div data-testid="vehicle" title={alt} data-icon={icon.options.html} />,
    TileLayer: () => null,
    Polyline,
    useMap: () => map,
    useMapEvent: (_: string, listener: () => void) => {
      map.drag = listener;
    },
  };
});

const live = { lat: -0.2, lon: -78.5, speed: 42.4, recordedAt: "2026-12-10T18:00:00Z", status: "ONLINE" };
const car = { kind: "VEHICLE", plate: "PBA-1234", vehicleType: "TRUCK", live };
const trip = { ...car, kind: "TRIP", tripStatus: "ACTIVE" };
/** From Ibarra to Quito: its end is 11 km from the vehicle. */
const line = { type: "LineString", coordinates: [[-78.12, 0.35], [-78.5, -0.3]] };
const reply = (status: number, body: unknown = {}) => ({ ok: status === 200, status, json: async () => body });

type Reply = ReturnType<typeof reply> | Error;
type Server = { track: Reply; route?: Reply; streets?: Partial<Record<"VEHICLE" | "ORIGIN" | "DESTINATION", Reply>> };

/** A false server: a test changes its answers, and the page sees them in its next request. */
async function openLink(path: string, server: Server) {
  window.history.pushState({}, "", path);
  const fetchMock = vi.fn(async (address: string) => {
    const url = new URL(address, "http://page");
    const of = url.searchParams.get("of") as "VEHICLE" | null;
    const answer = of ? (server.streets?.[of] ?? reply(200)) : url.pathname.endsWith("/route") ? (server.route ?? reply(404)) : server.track;
    if (answer instanceof Error) throw answer;
    return answer;
  });
  vi.stubGlobal("fetch", fetchMock);
  render(<App />);
  await act(async () => vi.advanceTimersByTimeAsync(0));
  const count = (end: string) => fetchMock.mock.calls.filter(([url]) => url.endsWith(end)).length;
  return { server, fetchMock, count };
}

const wait = (ms = POLL_MS) => act(async () => vi.advanceTimersByTimeAsync(ms));
const title = () => screen.getByRole("heading").textContent;
const icon = () => screen.getByTestId("vehicle").dataset.icon;
const stepNow = () => document.querySelector('[aria-current="step"]')?.textContent;
/** 6:05, 18:05 or 6:05 PM. */
const HOUR = /\d:\d\d/;

describe("App", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    expect(document.body.textContent).not.toMatch(HOUR);
    cleanup();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("asks for the link when the page has no token", async () => {
    const { fetchMock } = await openLink("/", { track: reply(404) });
    expect(screen.getByRole("alert").textContent).toContain("tracking link");
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("follows the vehicle until the customer drags the map", async () => {
    const { server } = await openLink("/track/abc", { track: reply(200, car) });
    expect(map.panTo).toHaveBeenLastCalledWith([-0.2, -78.5], expect.anything());
    act(() => map.drag());
    server.track = reply(200, { ...car, live: { ...live, lat: -0.3 } });
    await wait();
    expect(map.panTo).toHaveBeenLastCalledWith([-0.2, -78.5], expect.anything());
    fireEvent.click(screen.getByRole("button", { name: "Follow vehicle" }));
    expect(map.panTo).toHaveBeenLastCalledWith([-0.3, -78.5], { animate: false });
  });

  it("keeps retrying on a server or network error", async () => {
    const { server } = await openLink("/track/abc", { track: reply(503) });
    expect(screen.getByRole("alert").textContent).toContain("Retrying");
    server.track = new Error("offline");
    await wait();
    expect(screen.getByRole("alert").textContent).toContain("No connection");
  });

  it("stops when the link expired", async () => {
    const { fetchMock } = await openLink("/track/old", { track: reply(410) });
    expect(screen.getByRole("alert").textContent).toContain("no longer available");
    await wait(STREET_MS);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  describe("link of a vehicle", () => {
    it("has the icon of its type, the street, the speed and the state, and no steps", async () => {
      const { count } = await openLink("/track/car", { track: reply(200, car), streets: { VEHICLE: reply(200, { street: "Avenida Amazonas" }) } });
      expect(title()).toBe("Vehicle PBA-1234");
      expect(screen.getByText("Live")).toBeTruthy();
      expect(screen.getByText("Avenida Amazonas · 42 km/h")).toBeTruthy();
      expect(icon()).toContain("fp-pin--normal");
      expect(icon()).toContain("fp-vehicle-icon--truck");
      expect(screen.queryByRole("list")).toBeNull();
      expect(count("/route")).toBe(0);
      expect(count("ORIGIN")).toBe(0);
    });

    it.each([
      ["PARKED", "Parked", "parked", "0 km/h"],
      ["TRACKING_STOPPED", "Tracking stopped", "stopped", null],
      ["NO_SIGNAL", "No signal", "no-signal", null],
      ["FUTURE_STATUS", "No signal", "no-signal", null],
    ])("shows %s without a reload and without an hour", async (status, label, state, speed) => {
      const { server } = await openLink("/track/car", { track: reply(200, car) });
      server.track = reply(200, { ...car, live: { ...live, speed: 0, status, stoppedAt: live.recordedAt } });
      await wait();
      expect(screen.getByText(label)).toBeTruthy();
      expect(icon()).toContain(`fp-pin--${state}`);
      expect(screen.queryByText(/km\/h/)?.textContent ?? null).toBe(speed);
    });

    it("waits for the first position", async () => {
      await openLink("/track/car", { track: reply(200, { ...car, live: undefined }) });
      expect(screen.getByText(/Waiting for the first position/)).toBeTruthy();
      expect(screen.queryByTestId("vehicle")).toBeNull();
    });

    it("asks for the street again only every 30 s, and works without it", async () => {
      const streets: Server["streets"] = { VEHICLE: reply(200, { nearPlace: "Parque El Ejido", city: "Quito" }) };
      const { count } = await openLink("/track/car", { track: reply(200, car), streets });
      expect(screen.getByText("Near Parque El Ejido · 42 km/h")).toBeTruthy();
      await wait(STREET_MS - POLL_MS);
      expect(count("VEHICLE")).toBe(1);
      streets.VEHICLE = new Error("offline");
      await wait();
      expect(count("VEHICLE")).toBe(2);
      expect(screen.getByText("42 km/h")).toBeTruthy();
    });
  });

  describe("link of a trip", () => {
    const streets = { ORIGIN: reply(200, { street: "Calle Sucre" }), DESTINATION: reply(200, { city: "Quito" }) };

    it("goes through its steps alone, without a reload", async () => {
      const { server, count } = await openLink("/track/trip", { track: reply(200, { ...trip, tripStatus: "PLANNED", live: undefined }), route: reply(200, line), streets });
      expect(title()).toBe("Your delivery has not started yet");
      expect(stepNow()).toBeUndefined();
      expect(count("/route")).toBe(0);

      server.track = reply(200, { ...trip, live: undefined });
      await wait();
      expect(title()).toBe("Your delivery is on the way");
      expect(stepNow()).toBe("Left the originCalle Sucre");

      server.track = reply(200, trip);
      await wait();
      expect(stepNow()).toBe("On the way42 km/h");

      // 890 m from the end of the route.
      server.track = reply(200, { ...trip, live: { ...live, lat: -0.292 } });
      await wait();
      expect(title()).toBe("Your delivery is near you");
      expect(stepNow()).toBe("Near you42 km/h");

      server.track = reply(200, { ...trip, tripStatus: "ARRIVED", arrivedAt: "2026-12-11T09:30:00Z", live: undefined });
      await wait();
      expect(title()).toBe("Your delivery has arrived");
      expect(stepNow()).toBe("DeliveredQuito");
      expect(screen.queryByText("Less than 1 km away")).toBeNull();
      expect(screen.queryByTestId("vehicle")).toBeNull();
      expect(count("/route")).toBe(1);
    });

    it("stops asking after the delivery", async () => {
      const { fetchMock } = await openLink("/track/trip", { track: reply(200, { ...trip, tripStatus: "ARRIVED", live: undefined }) });
      await wait(STREET_MS);
      expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it("draws the planned route with its destination", async () => {
      await openLink("/track/trip", { track: reply(200, trip), route: reply(200, line) });
      expect(screen.getByTestId("route").textContent).toBe("0.35,-78.12 -0.3,-78.5");
      expect(screen.getByTestId("destination").textContent).toBe("-0.3,-78.5");
    });

    it("reads the line again when another route of the customer starts", async () => {
      const { server } = await openLink("/track/trip", { track: reply(200, trip), route: reply(200, line) });
      server.track = reply(200, { ...trip, tripStatus: "PLANNED", live: undefined });
      await wait();
      expect(screen.queryByTestId("route")).toBeNull();
      server.track = reply(200, trip);
      server.route = reply(200, { ...line, coordinates: [[-78.5, 1], [-78.4, 2]] });
      await wait();
      expect(screen.getByTestId("destination").textContent).toBe("2,-78.4");
    });

    it("never shows a position when the trip is not active", async () => {
      await openLink("/track/trip", { track: reply(200, { ...trip, tripStatus: "PLANNED" }) });
      expect(screen.queryByTestId("vehicle")).toBeNull();
      expect(screen.queryByText("Live")).toBeNull();
    });

    it("keeps the vehicle when the route fails", async () => {
      await openLink("/track/trip", { track: reply(200, trip), route: new Error("route") });
      expect(screen.getByTestId("vehicle")).toBeTruthy();
      expect(stepNow()).toBe("On the way42 km/h");
      expect(screen.queryByTestId("route")).toBeNull();
    });
  });
});
