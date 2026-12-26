import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { timeAgo, timeLabel } from "@fleetpulse/ui";
import type { DivIcon } from "leaflet";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { App, POLL_MS } from "./App";

const map = vi.hoisted(() => ({
  panTo: vi.fn(),
  drag: () => {},
  getContainer: () => document.body,
  getPane: () => undefined,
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
const reply = (status: number, body: unknown = {}) => ({ ok: status === 200, status, json: async () => body });

const icon = () => screen.getByTestId("vehicle").dataset.icon;

async function openLink(path: string, ...replies: (object | Error)[]) {
  window.history.pushState({}, "", path);
  const fetchMock = vi.fn();
  replies.forEach((r) => (r instanceof Error ? fetchMock.mockRejectedValueOnce(r) : fetchMock.mockResolvedValueOnce(r)));
  vi.stubGlobal("fetch", fetchMock);
  render(<App />);
  await act(async () => {});
  return fetchMock;
}

describe("App", () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("asks for the link when the page has no token", async () => {
    await openLink("/");
    expect(screen.getByRole("alert").textContent).toContain("tracking link");
  });

  it("follows the vehicle until the customer drags the map", async () => {
    const moved = reply(200, { plate: "PBA-1234", live: { ...live, lat: -0.3 } });
    await openLink("/track/abc", reply(200, { plate: "PBA-1234", live }), moved, moved);
    expect(map.panTo).toHaveBeenLastCalledWith([-0.2, -78.5], expect.anything());
    act(() => map.drag());
    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(map.panTo).toHaveBeenLastCalledWith([-0.2, -78.5], expect.anything());
    fireEvent.click(screen.getByRole("button", { name: "Follow vehicle" }));
    expect(map.panTo).toHaveBeenLastCalledWith([-0.3, -78.5], { animate: false });
  });

  it("shows the vehicle and refreshes it every 5 s", async () => {
    const fetchMock = await openLink(
      "/track/abc",
      reply(200, { plate: "PBA-1234", live }),
      reply(200, { plate: "PBA-1234", live: { ...live, status: "PARKED" } }),
      reply(200, { plate: "PBA-1234", live: { ...live, status: "NO_SIGNAL" } }),
    );
    expect(fetchMock).toHaveBeenCalledWith("/api/public/track/abc");
    expect(screen.getByRole("heading").textContent).toBe("Vehicle PBA-1234");
    expect(screen.getByRole("status").textContent).toContain("Online · 42 km/h");

    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(screen.getByRole("status").textContent).toContain("Parked");
    expect(icon()).toContain("fp-pin--parked");

    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(screen.getByRole("status").textContent).toContain("No signal · Last 42 km/h");
    expect(icon()).toContain("fp-pin--no-signal");
  });

  it("shows the stop and last position times until tracking resumes", async () => {
    const stoppedAt = "2026-12-11T08:05:00Z";
    const data = (state: typeof live & { stoppedAt?: string }) => reply(200, { plate: "PBA-1234", live: state });
    await openLink("/track/abc", data(live), data({ ...live, status: "TRACKING_STOPPED", stoppedAt }),
      data({ ...live, recordedAt: "2026-12-11T08:06:00Z" }));
    const status = () => screen.getByRole("status").textContent;
    expect(status()).toContain("Online");

    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(status()).toContain(`Tracking stopped · ${timeLabel(stoppedAt)}`);
    expect(status()).toContain(`Last position · ${timeAgo(live.recordedAt)} (${timeLabel(live.recordedAt)})`);
    expect(icon()).toContain("fp-pin--stopped");

    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(status()).toContain("Online");
    expect(status()).not.toContain(timeLabel(stoppedAt));
    expect(icon()).toContain("fp-pin--normal");
  });

  it("shows No signal for an unknown status", async () => {
    await openLink("/track/abc", reply(200, { plate: "PBA-1234", live: { ...live, status: "FUTURE_STATUS" } }));
    expect(screen.getByRole("status").textContent).toContain("No signal");
    expect(icon()).toContain("fp-pin--no-signal");
  });

  it("waits for the first position", async () => {
    await openLink("/track/abc", reply(200, { plate: "PBA-1234" }));
    expect(screen.getByText(/Waiting for the first position/)).toBeTruthy();
  });

  it("stops polling when the link expired", async () => {
    const fetchMock = await openLink("/track/old", reply(410));
    expect(screen.getByRole("alert").textContent).toContain("no longer available");
    await act(async () => vi.advanceTimersByTime(POLL_MS * 2));
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("keeps retrying on a server or network error", async () => {
    await openLink("/track/abc", reply(503), new Error("offline"));
    expect(screen.getByRole("alert").textContent).toContain("Retrying");
    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(screen.getByRole("alert").textContent).toContain("No connection");
  });

  it("shows that a planned trip has not started yet and no map", async () => {
    const fetchMock = await openLink("/track/trip", reply(200, { kind: "TRIP", plate: "PBA-1234", tripStatus: "PLANNED", live }));
    expect(screen.getByText("The trip has not started yet")).toBeTruthy();
    expect(screen.queryByTestId("vehicle")).toBeNull();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenCalledWith("/api/public/track/trip");
  });

  it("shows an active trip with the live map and its route read once", async () => {
    const geometry = { type: "LineString", coordinates: [[-78.5, -0.2], [-78.4, -0.1]] };
    const body = { kind: "TRIP", plate: "PBA-1234", tripStatus: "ACTIVE", live };
    const fetchMock = await openLink("/track/trip", reply(200, body), reply(200, geometry));
    await act(async () => {});

    expect(fetchMock).toHaveBeenCalledWith("/api/public/track/trip/route");
    expect(screen.getByRole("status").textContent).toContain("Online · 42 km/h");
    expect(screen.getByTestId("route").textContent).toBe("-0.2,-78.5 -0.1,-78.4");
    expect(screen.getByTestId("destination").textContent).toBe("-0.1,-78.4");

    fetchMock.mockResolvedValue(reply(200, body));
    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(fetchMock.mock.calls.filter(([url]) => String(url).endsWith("/route"))).toHaveLength(1);
  });

  it("reads the line again when another route of the customer starts", async () => {
    const line = (lat: number) => reply(200, { type: "LineString", coordinates: [[-78.5, lat], [-78.4, lat]] });
    const trip = (tripStatus: string) => reply(200, { kind: "TRIP", plate: "PBA-1234", tripStatus, live });
    await openLink("/track/trip", trip("ACTIVE"), line(1), trip("PLANNED"), trip("ACTIVE"), line(2));
    await act(async () => {});
    expect(screen.getByTestId("route").textContent).toBe("1,-78.5 1,-78.4");
    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(screen.queryByTestId("route")).toBeNull();
    await act(async () => vi.advanceTimersByTime(POLL_MS));
    await act(async () => {});
    expect(screen.getByTestId("route").textContent).toBe("2,-78.5 2,-78.4");
  });

  it("keeps the vehicle when the route fails", async () => {
    await openLink("/track/trip", reply(200, { kind: "TRIP", plate: "PBA-1234", tripStatus: "ACTIVE", live }), new Error("route"));
    await act(async () => {});

    expect(icon()).toContain("fp-pin--normal");
    expect(screen.queryByTestId("route")).toBeNull();
  });

  it("shows the arrival time without a map and keeps polling until the trip ends", async () => {
    const arrivedAt = "2026-12-11T09:30:00Z";
    const fetchMock = await openLink(
      "/track/trip",
      reply(200, { kind: "TRIP", plate: "PBA-1234", tripStatus: "ARRIVED", arrivedAt, live }),
      reply(410),
    );
    expect(screen.getByRole("status").textContent).toBe(`Arrived · ${timeLabel(arrivedAt)}`);
    expect(screen.queryByTestId("vehicle")).toBeNull();
    expect(fetchMock).toHaveBeenCalledTimes(1);

    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(screen.getByRole("alert").textContent).toContain("no longer available");
  });

  it("keeps a vehicle link as before and never reads a route", async () => {
    const body = { kind: "VEHICLE", plate: "PBA-1234", live };
    const fetchMock = await openLink("/track/car", reply(200, body));
    expect(screen.getByRole("heading").textContent).toBe("Vehicle PBA-1234");
    expect(screen.getByRole("status").textContent).toContain("Online · 42 km/h");
    expect(icon()).toContain("fp-pin--normal");

    fetchMock.mockResolvedValue(reply(200, body));
    await act(async () => vi.advanceTimersByTime(POLL_MS));
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls.filter(([url]) => String(url).endsWith("/route"))).toHaveLength(0);
  });
});
