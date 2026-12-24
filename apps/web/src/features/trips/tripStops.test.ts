import { describe, expect, it } from "vitest";
import type { Trip, TripRoute } from "../../model/trips";
import { tripStops, tripSummary } from "./tripStops";

const TULCAN = { name: "Tulcán", lat: 0.81, lon: -77.72 };
const QUITO = { name: "Quito", lat: -0.18, lon: -78.47 };
const MACHACHI = { name: "Machachi", lat: -0.51, lon: -78.57 };
const NOW = "2026-12-24T10:00:00Z";
const IN_QUITO: [number, number] = [QUITO.lat, QUITO.lon];
const IN_MACHACHI: [number, number] = [MACHACHI.lat, MACHACHI.lon];

const route = (id: string, origin: TripRoute["origin"], destination: TripRoute["destination"], status: TripRoute["status"]): TripRoute => ({
  id, origin, destination, status, reversed: false, arrivedFar: false, startedAt: status === "PLANNED" ? null : NOW,
});
const trip = (status: Trip["status"], ...routes: TripRoute[]): Trip => ({
  id: "t", vehicleId: "v", vehiclePlate: "PBA-1234", status, createdAt: NOW, startedAt: status === "PLANNED" ? null : NOW, routes,
});
const draw = (one: Trip, position: [number, number] | null) =>
  tripStops(one, position).map((stop) => [stop.place.name, stop.state, stop.free ? "free" : "", stop.vehicle ?? ""].join(" ").trim());

describe("a load in another place between two routes (FTW-249)", () => {
  const first = route("1", TULCAN, QUITO, "ARRIVED");
  const between = trip("ACTIVE", first, route("2", MACHACHI, TULCAN, "PLANNED"));

  it("goes to load without a planned path", () => {
    expect(draw(between, IN_QUITO)).toEqual(["Tulcán arrived", "Quito arrived", "Machachi active free moving", "Tulcán planned"]);
    expect(tripSummary(between, tripStops(between, IN_QUITO), IN_QUITO)).toEqual({
      label: "Going to the start of route 2", place: "Machachi", count: "Route 2 of 2",
      detail: "About 38 km away. The route starts alone when the vehicle leaves.",
    });
  });

  it("waits there while it loads", () => {
    const stops = tripStops(between, IN_MACHACHI);
    expect(stops[2]).toMatchObject({ state: "arrived", vehicle: "waiting", starts: 2 });
    expect(tripSummary(between, stops, IN_MACHACHI)).toMatchObject({ label: "Waiting in", place: "Machachi" });
  });

  it("goes back from there", () => {
    const back = trip("ACTIVE", first, route("2", MACHACHI, TULCAN, "ACTIVE"));
    expect(draw(back, null)).toEqual(["Tulcán arrived", "Quito arrived", "Machachi arrived free", "Tulcán active  moving"]);
    expect(tripSummary(back, tripStops(back, null), null)).toMatchObject({ label: "On the way to", place: "Tulcán" });
  });
});

describe("the other moments of a trip", () => {
  it("writes a place once and waits in it when the next route starts there", () => {
    const one = trip("ACTIVE", route("1", TULCAN, QUITO, "ARRIVED"), route("2", QUITO, MACHACHI, "PLANNED"));
    expect(draw(one, null)).toEqual(["Tulcán arrived", "Quito arrived  waiting", "Machachi planned"]);
  });

  it("goes to the next start after a canceled route", () => {
    const one = trip("ACTIVE", route("1", TULCAN, QUITO, "CANCELED"), route("2", QUITO, MACHACHI, "PLANNED"));
    expect(draw(one, null)).toEqual(["Tulcán arrived", "Quito canceled  moving", "Machachi planned"]);
    expect(tripSummary(one, tripStops(one, null), null).detail).toBe("The route starts alone when the vehicle leaves.");
  });

  it("says from where to where before the start, and how many arrivals at the end", () => {
    const planned = trip("PLANNED", route("1", TULCAN, QUITO, "PLANNED"));
    expect(draw(planned, null)).toEqual(["Tulcán planned", "Quito planned"]);
    expect(tripSummary(planned, [], null)).toMatchObject({ label: "From Tulcán to", place: "Quito", count: "1 route" });
    const ended = trip("ENDED", route("1", TULCAN, QUITO, "ARRIVED"), route("2", QUITO, TULCAN, "CANCELED"));
    expect(tripSummary(ended, [], null)).toMatchObject({ label: "Finished in", place: "Quito", count: "1 of 2 routes" });
    expect(tripSummary(trip("ENDED", route("1", TULCAN, QUITO, "CANCELED")), [], null).label).toBe("Ended without arrivals");
  });
});
