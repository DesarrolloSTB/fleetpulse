import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import type { DivIcon } from "leaflet";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { App } from "./App";
import { STREET_MS } from "./places";
import { POLL_MS } from "./useTrack";

const map = vi.hoisted(() => ({
  flyToBounds: vi.fn(),
  flyTo: vi.fn(),
  setView: vi.fn(),
  panTo: vi.fn(),
  drag: () => {},
  land: () => {},
  once: (_: string, listener: () => void) => {
    map.land = listener;
  },
  off: () => {},
  getZoom: () => 15,
  // One pixel is one degree here, so the middle of the free map is easy to read.
  project: ([lat, lon]: [number, number]) => ({ add: () => [lat, lon] }),
  unproject: (place: [number, number]) => place,
  getContainer: () => document.body,
  getPane: () => undefined,
}));

// jsdom cannot draw Leaflet layers: the map pieces only render what they get.
vi.mock("react-leaflet", () => {
  const text = (line: [number, number][]) => line.map(([lat, lon]) => `${lat},${lon}`).join(" ");
  return {
    MapContainer: ({ children }: { children?: ReactNode }) => <div data-testid="map">{children}</div>,
    Marker: ({ icon, alt, position }: { icon: DivIcon; alt: string; position: [number, number] }) => (
      <div title={alt} data-icon={icon.options.html} data-at={position.join()} />
    ),
    TileLayer: () => null,
    Polyline: ({ positions, className }: { positions: [number, number][]; className: string }) => <div data-testid={className}>{text(positions)}</div>,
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
const line = { type: "LineString", coordinates: [[-78.12, 0.35], [-78.5, -0.2], [-78.5, -0.3]] };
const ALL = [[0.35, -78.12], [-0.2, -78.5], [-0.3, -78.5]];
const reply = (status: number, body: unknown = {}) => ({ ok: status === 200, status, json: async () => body });

type Reply = ReturnType<typeof reply> | Error;
type Server = { track: Reply | Promise<Reply>; route?: Reply; way?: Reply; streets?: Partial<Record<"VEHICLE" | "ORIGIN" | "DESTINATION" | "NEXT_ORIGIN" | "NEXT_DESTINATION", Reply>> };

/** A false server: a test changes its answers, and the page sees them in its next request. */
async function openLink(path: string, server: Server) {
  window.history.pushState({}, "", path);
  const fetchMock = vi.fn(async (address: string) => {
    const url = new URL(address, "http://page");
    const of = url.searchParams.get("of") as "VEHICLE" | null;
    const lines = { route: server.route, positions: server.way };
    const line = url.pathname.split("/").at(-1) as "route";
    const answer = await (of ? (server.streets?.[of] ?? reply(200)) : line in lines ? (lines[line] ?? reply(404)) : server.track);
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
const title = () => screen.getByRole("status").textContent;
const vehicle = () => screen.queryByTitle("PBA-1234");
const drawn = (part: "done" | "rest" | "plan") => screen.queryAllByTestId(`track-line--${part}`).map((part) => part.textContent).join("") || undefined;
const stepNow = () => document.querySelector('[aria-current="step"]')?.textContent;
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
/** 6:05, 18:05 or 6:05 PM. */
const HOUR = /\d:\d\d/;

describe("App", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    // Only a private link says when it ends.
    if (!document.querySelector(".track-end")) expect(document.body.textContent).not.toMatch(HOUR);
    cleanup();
    vi.restoreAllMocks();
    vi.clearAllMocks();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("asks for the link when the page has no token", async () => {
    const { fetchMock } = await openLink("/", { track: reply(404) });
    expect(screen.getByRole("alert").textContent).toContain("Open your tracking link");
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it.each([
    [404, "Este enlace no existe"],
    [410, "Este enlace ya terminó"],
  ])("is in Spanish on a phone in Spanish, also after a %s", async (status, ended) => {
    vi.spyOn(navigator, "language", "get").mockReturnValue("es-EC");
    const { server } = await openLink("/track/trip", { track: reply(200, trip), route: reply(200, line), streets: { VEHICLE: reply(200, { nearPlace: "Parque El Ejido" }) } });
    expect(title()).toBe("Tu carga está en camino");
    expect(stepNow()).toBe("En camino");
    expect(screen.getByText("En vivo")).toBeTruthy();
    expect(screen.getByText("Cerca de Parque El Ejido")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Seguir" })).toBeTruthy();
    server.track = reply(status);
    await wait();
    expect(screen.getByRole("heading").textContent).toBe(ended);
  });

  it("keeps retrying on a server or network error", async () => {
    const { server } = await openLink("/track/abc", { track: reply(503) });
    expect(screen.getByRole("alert").textContent).toContain("Retrying");
    server.track = reply(200, car);
    await wait();
    expect(screen.queryByRole("alert")).toBeNull();
    server.track = new Error("offline");
    await wait();
    expect(screen.getByRole("alert").textContent).toBe("No connection. Retrying…");
    expect(vehicle()).toBeTruthy();
  });

  it("says nothing about a short limit of the network, only about a long one", async () => {
    const { server } = await openLink("/track/abc", { track: reply(429) });
    await wait(2 * POLL_MS);
    expect(screen.queryByRole("alert")).toBeNull();
    server.track = reply(200, car);
    await wait();
    expect(vehicle()).toBeTruthy();
    server.track = reply(429);
    await wait(3 * POLL_MS);
    expect(screen.queryByRole("alert")).toBeNull();
    await wait();
    expect(screen.getByRole("alert").textContent).toContain("Retrying");
  });

  it.each([
    [410, "This link has ended"],
    [404, "This link does not exist"],
  ])("stops and has no map after a %s", async (status, text) => {
    const { fetchMock } = await openLink("/track/old", { track: reply(status) });
    expect(screen.getByRole("heading").textContent).toBe(text);
    expect(screen.queryByTestId("map")).toBeNull();
    await wait(STREET_MS);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("slides the card over the map on a phone", async () => {
    vi.stubGlobal("matchMedia", () => ({ matches: true, addEventListener: () => {}, removeEventListener: () => {} }));
    await openLink("/track/car", { track: reply(200, car) });
    expect(screen.getByRole("region", { name: "Tracking" }).className).toBe("fp-sheet__panel");
  });

  describe("link of a vehicle", () => {
    it("has the icon of its type, the place, the speed and the state, and no steps", async () => {
      const { count } = await openLink("/track/car", { track: reply(200, car), streets: { VEHICLE: reply(200, { street: "Avenida Amazonas", city: "Quito" }) } });
      expect(title()).toBe("PBA-1234");
      expect(screen.getByText("Live")).toBeTruthy();
      expect(screen.getByText("Avenida Amazonas")).toBeTruthy();
      expect(screen.getByText("Quito")).toBeTruthy();
      expect(screen.getByText("42").textContent).toBe("42 km/h");
      expect(vehicle()?.dataset.icon).toContain("fp-pin--normal");
      expect(vehicle()?.dataset.icon).toContain("fp-vehicle-icon--truck");
      expect(screen.queryByRole("list")).toBeNull();
      expect(screen.queryByRole("button", { name: "Trip" })).toBeNull();
      expect(count("/route")).toBe(0);
      expect(count("ORIGIN")).toBe(0);
    });

    it("opens where the vehicle is and follows it until the customer drags the map", async () => {
      const { server } = await openLink("/track/abc", { track: reply(200, car) });
      expect(map.setView).toHaveBeenCalledExactlyOnceWith([-0.2, -78.5], 15, { animate: false });
      server.track = reply(200, { ...car, live: { ...live, lat: -0.25 } });
      await wait();
      expect(map.panTo).toHaveBeenLastCalledWith([-0.25, -78.5], expect.anything());
      act(() => map.drag());
      server.track = reply(200, { ...car, live: { ...live, lat: -0.3 } });
      await wait();
      expect(map.panTo).toHaveBeenLastCalledWith([-0.25, -78.5], expect.anything());
      press("Follow");
      expect(map.flyTo).toHaveBeenLastCalledWith([-0.3, -78.5], 15, expect.anything());
    });

    it.each([
      ["PARKED", "Parked", "parked", "0 km/h"],
      ["TRACKING_STOPPED", "Tracking stopped", "stopped", undefined],
      ["NO_SIGNAL", "No signal", "no-signal", undefined],
      ["FUTURE_STATUS", "No signal", "no-signal", undefined],
    ])("shows %s without a reload and without an hour", async (status, label, state, speed) => {
      const { server } = await openLink("/track/car", { track: reply(200, car) });
      server.track = reply(200, { ...car, live: { ...live, speed: 0, status, stoppedAt: live.recordedAt } });
      await wait();
      expect(screen.getByText(label)).toBeTruthy();
      expect(vehicle()?.dataset.icon).toContain(`fp-pin--${state}`);
      expect(document.querySelector(".track-speed")?.textContent).toBe(speed);
    });

    it("waits for the first position", async () => {
      await openLink("/track/car", { track: reply(200, { ...car, live: undefined }) });
      expect(screen.getByText(/Waiting for the first position/)).toBeTruthy();
      expect(screen.queryByTestId("map")).toBeNull();
    });

    it("asks for the street again only every 30 s, and works without it", async () => {
      const streets: Server["streets"] = { VEHICLE: reply(200, { nearPlace: "Parque El Ejido", city: "Quito" }) };
      const { count } = await openLink("/track/car", { track: reply(200, car), streets });
      expect(screen.getByText("Near Parque El Ejido")).toBeTruthy();
      await wait(STREET_MS - POLL_MS);
      expect(count("VEHICLE")).toBe(1);
      streets.VEHICLE = new Error("offline");
      await wait();
      expect(count("VEHICLE")).toBe(2);
      expect(screen.getByText("On the map")).toBeTruthy();
    });
  });

  describe("private link", () => {
    const details = { untilArrival: true, hasNextTrip: true, driverName: "Carlos M.", driverPhone: "+593 99 000 0002", tripStartedAt: "2026-12-10T15:00:00Z" };
    const moving = { ...live, movement: { moving: true, since: "2026-12-10T16:40:00Z" }, gpsSignal: "GOOD" };
    const shared = { ...car, live: moving, details, expiresAt: "2027-01-09T18:00:00Z" };
    const city = (name: string) => reply(200, { street: "Calle Sucre", city: name });
    const streets = { VEHICLE: city("Ibarra"), ORIGIN: city("Tulcán"), DESTINATION: city("Quito"), NEXT_ORIGIN: city("Quito"), NEXT_DESTINATION: city("Ambato") };
    const way = { ...line, coordinates: [[-78.3, 0], [-78.5, -0.2]] };
    const call = () => screen.queryAllByRole("link", { name: "Call" });
    beforeEach(() => vi.setSystemTime("2026-12-10T18:00:00Z"));

    it("has the driver, the trip of now with its route, the next one and the signal", async () => {
      const { count } = await openLink("/track/car", { track: reply(200, shared), route: reply(200, line), way: reply(200, way), streets });
      expect(title()).toBe("PBA-1234 is going to Quito");
      expect(screen.getByText("Moving")).toBeTruthy();
      expect(screen.getByText("Ibarra · moving for 1 h 20 min")).toBeTruthy();
      expect(screen.getAllByRole("listitem").map((row) => row.textContent)).toEqual([
        "CMCarlos M.DriverCall",
        "Tulcán to QuitoNext: Quito to Ambato",
        "Good signalLast position: now",
      ]);
      expect(call()[0]!.getAttribute("href")).toBe("tel:+593990000002");
      expect(screen.getByText("This link ends on the arrival in Quito.")).toBeTruthy();
      expect(drawn("rest")).toBe("0.35,-78.12 -0.2,-78.5 -0.3,-78.5");
      expect(drawn("done")).toBe("0,-78.3 -0.2,-78.5");
      expect(screen.queryByRole("alert")).toBeNull();
      expect(count("/route")).toBe(1);
    });

    it("draws the way since the link was created, and each new place goes after it", async () => {
      const server: Server = { track: reply(200, { ...shared, details: { ...details, tripStartedAt: undefined } }), way: new Error("offline") };
      const { count } = await openLink("/track/car", server);
      expect(drawn("done")).toBeUndefined();
      server.way = reply(200, way);
      await wait();
      expect(drawn("done")).toBe("0,-78.3 -0.2,-78.5");
      server.track = reply(200, { ...shared, live: { ...moving, lat: -0.25 } });
      await wait();
      // The vehicle is still on its way to the new place.
      expect(drawn("done")).toBe("0,-78.3 -0.2,-78.5");
      await wait();
      await wait();
      expect(drawn("done")).toBe("0,-78.3 -0.2,-78.5 -0.25,-78.5");
      expect(count("/positions")).toBe(2);
    });

    it("has a red band while the driver asks for help, with only one button to call", async () => {
      const sos = { ...details, sosAt: "2026-12-10T17:58:00Z" };
      const { server } = await openLink("/track/car", { track: reply(200, { ...shared, details: sos }), route: reply(200, line), streets });
      expect(screen.getByRole("alert").textContent).toBe("Carlos M. asked for help2 min ago · IbarraCall");
      expect(call()).toHaveLength(1);
      expect(title()).toBe("PBA-1234 was going to Quito");
      expect(vehicle()?.dataset.icon).toContain("fp-pin--sos");
      server.track = reply(200, shared);
      await wait();
      expect(screen.queryByRole("alert")).toBeNull();
      expect(vehicle()?.dataset.icon).toContain("fp-pin--normal");
    });

    it("goes on with the next trip, and stays with the vehicle when there are no more", async () => {
      const { server, count } = await openLink("/track/car", { track: reply(200, shared), route: reply(200, line), streets });
      press("Trip");
      server.track = reply(200, { ...shared, details: { untilArrival: false, hasNextTrip: true } });
      await wait();
      expect(title()).toBe("PBA-1234");
      expect(screen.getByText("Next trip").previousSibling!.textContent).toBe("Quito to Ambato");
      expect(screen.getByText(/^This link ends on Jan 9, 2027/).textContent).toBeTruthy();
      expect(drawn("rest")).toBeUndefined();
      expect(screen.queryByRole("button", { name: "Trip" })).toBeNull();
      expect(count("/route")).toBe(1);

      server.track = reply(200, { ...shared, live: { ...moving, status: "NO_SIGNAL" }, details: { ...details, hasNextTrip: false, tripStartedAt: "2026-12-10T17:59:00Z" } });
      server.route = reply(200, { ...line, coordinates: [[-78.5, 1], [-78.4, 2]] });
      await wait();
      expect(drawn("rest")).toBe("1,-78.5 2,-78.4");
      expect(screen.getByText("No signal")).toBeTruthy();
      expect(screen.queryByText(/moving for/)).toBeNull();
    });

    it("says the streets of a trip inside one city, and no time in the first minute", async () => {
      const near = { VEHICLE: city("Quito"), ORIGIN: reply(200, { street: "Calle Sucre", city: "Quito" }), DESTINATION: reply(200, { street: "Avenida Amazonas", city: "Quito" }) };
      const live = { ...moving, movement: { moving: true, since: "2026-12-10T17:59:30Z" } };
      await openLink("/track/car", { track: reply(200, { ...shared, live, details: { ...details, hasNextTrip: false } }), route: reply(200, line), streets: near });
      expect(title()).toBe("PBA-1234 is going to Avenida Amazonas");
      expect(document.body.textContent).toContain("Calle Sucre to Avenida Amazonas");
      expect(screen.getByText("This link ends on the arrival in Avenida Amazonas.")).toBeTruthy();
      expect(screen.queryByText(/moving for/)).toBeNull();
    });

    it("works without a driver, a trip or a position", async () => {
      await openLink("/track/car", { track: reply(200, { ...car, live: undefined, details: { untilArrival: true, hasNextTrip: false, sosAt: "2026-12-10T17:58:00Z" } }) });
      expect(title()).toBe("PBA-1234");
      expect(screen.getByRole("alert").textContent).toBe("Driver asked for help2 min ago");
      expect(screen.getByText("Waiting for the first position…")).toBeTruthy();
      expect(screen.queryAllByRole("listitem")).toHaveLength(0);
      expect(screen.getByText("This link ends on the arrival.")).toBeTruthy();
    });
  });

  describe("link of a trip", () => {
    const streets = { ORIGIN: reply(200, { street: "Calle Sucre", city: "Ibarra" }), DESTINATION: reply(200, { street: "Avenida Amazonas", city: "Quito" }) };
    const waiting = { ...trip, tripStatus: "PLANNED", live: undefined };
    const arrived = { ...trip, tripStatus: "ARRIVED", arrivedAt: "2026-12-11T09:30:00Z", live: undefined };

    it("goes through its steps alone, without a reload", async () => {
      const { server } = await openLink("/track/trip", { track: reply(200, waiting), route: reply(200, line), streets });
      expect(title()).toBe("Your load is ready to leave");
      expect(stepNow()).toBe("Ready");
      expect(document.body.textContent).toContain("Ibarra to Quito");
      expect(screen.getByText("You will see the vehicle here when it leaves.")).toBeTruthy();
      expect(vehicle()).toBeNull();
      expect(drawn("plan")).toBe("0.35,-78.12 -0.2,-78.5 -0.3,-78.5");
      expect(map.flyToBounds).toHaveBeenLastCalledWith(ALL, expect.objectContaining({ animate: false }));

      server.track = reply(200, { ...trip, live: undefined });
      await wait();
      expect(title()).toBe("Your load is on the way");
      expect(screen.getByText(/Waiting for the first position/)).toBeTruthy();

      server.track = reply(200, trip);
      await wait();
      expect(stepNow()).toBe("On the way");
      expect(vehicle()).toBeTruthy();
      expect(drawn("done")).toBe("0.35,-78.12 -0.2,-78.5");
      expect(drawn("rest")).toBe("-0.2,-78.5 -0.3,-78.5");
      expect(map.flyToBounds).toHaveBeenLastCalledWith(ALL, expect.anything());

      // 890 m from the end of the route: the map gets closer.
      server.track = reply(200, { ...trip, live: { ...live, lat: -0.292 } });
      await wait();
      expect(title()).toBe("Your load is near you");
      expect(stepNow()).toBe("Near you");
      expect(map.flyToBounds).toHaveBeenLastCalledWith([[-0.292, -78.5], [-0.3, -78.5]], expect.anything());

      server.track = reply(200, arrived);
      await wait();
      expect(title()).toBe("Your load has arrived");
      expect(stepNow()).toBe("Delivered");
      expect(screen.getByText("Avenida Amazonas")).toBeTruthy();
      expect(vehicle()).toBeNull();
      expect(screen.getByTitle("Destination").dataset.icon).toContain("✓");
      expect(map.flyToBounds).toHaveBeenLastCalledWith(ALL, expect.anything());
      expect(screen.queryByRole("button", { name: "Follow" })).toBeNull();
    });

    it("stops asking after the delivery", async () => {
      const { count } = await openLink("/track/trip", { track: reply(200, arrived), route: reply(200, line) });
      await wait(STREET_MS);
      expect(count("/track/trip")).toBe(1);
      expect(count("/route")).toBe(1);
    });

    it("does not go back when a slow answer comes after the delivery", async () => {
      const { server } = await openLink("/track/trip", { track: reply(200, trip), route: reply(200, line) });
      let answerNow = (_: Reply) => {};
      server.track = new Promise((resolve) => {
        answerNow = resolve;
      });
      await wait();
      server.track = reply(200, { ...trip, tripStatus: "ARRIVED", live: undefined });
      await wait();
      answerNow(reply(200, trip));
      await wait();
      expect(stepNow()).toBe("Delivered");
    });

    it("follows the vehicle when the customer asks, and goes back to the trip", async () => {
      const { server } = await openLink("/track/trip", { track: reply(200, trip), route: reply(200, line) });
      expect(map.setView).not.toHaveBeenCalled();
      press("Follow");
      expect(map.flyTo).toHaveBeenLastCalledWith([-0.2, -78.5], 15, expect.anything());
      act(() => map.land());
      server.track = reply(200, { ...trip, live: { ...live, lat: -0.21 } });
      await wait();
      expect(map.panTo).toHaveBeenLastCalledWith([-0.21, -78.5], expect.anything());
      press("Trip");
      expect(map.flyToBounds).toHaveBeenCalledTimes(2);
    });

    it("says the streets when the trip stays in one city", async () => {
      await openLink("/track/trip", { track: reply(200, trip), streets: { ...streets, ORIGIN: reply(200, { street: "Calle Sucre", city: "Quito" }) } });
      expect(document.body.textContent).toContain("Calle Sucre to Avenida Amazonas");
    });

    it("reads the route again when another trip of the customer comes", async () => {
      const { server } = await openLink("/track/trip", { track: reply(200, trip), route: reply(200, line) });
      server.track = reply(200, waiting);
      server.route = reply(200, { ...line, coordinates: [[-78.5, 1], [-78.4, 2]] });
      await wait();
      expect(drawn("plan")).toBe("1,-78.5 2,-78.4");
    });

    it("never shows a position when the trip is not active", async () => {
      await openLink("/track/trip", { track: reply(200, { ...trip, tripStatus: "PLANNED" }), route: reply(200, line) });
      expect(vehicle()).toBeNull();
      expect(screen.queryByText("Live")).toBeNull();
    });

    it("keeps the vehicle when the route fails, and asks for it again", async () => {
      const { server } = await openLink("/track/trip", { track: reply(200, trip), route: new Error("route") });
      expect(vehicle()).toBeTruthy();
      expect(stepNow()).toBe("On the way");
      expect(drawn("rest")).toBeUndefined();
      server.route = reply(200, line);
      await wait();
      expect(drawn("rest")).toBe("-0.2,-78.5 -0.3,-78.5");
    });
  });
});
