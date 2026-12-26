import { describe, expect, it } from "vitest";
import { active, arrived, planned, route, second } from "./tripFixtures";
import { doneTrips, moved, openTrips } from "./vehicleTrips";

describe("openTrips", () => {
  it("has the trip of now and the next ones of each vehicle, with the ones on the road first", () => {
    const other = { ...planned, vehicleId: "v2", vehiclePlate: "PBB-5678" };
    const [first, last] = openTrips([other, active, arrived]);
    expect(first).toMatchObject({ vehicleId: "v1", between: false, now: { trip: { id: "leg1" } }, next: [{ trip: { id: "leg2" } }] });
    expect(last).toMatchObject({ vehicleId: "v2", between: false, next: [{ trip: { id: "leg1" } }] });
    expect(last!.now).toBeUndefined();
  });

  it("puts together two lists of the same vehicle", () => {
    const [only, ...rest] = openTrips([planned, active]);
    expect(rest).toEqual([]);
    expect(only!.next.map(({ list }) => list.id)).toEqual(["t2", "t1"]);
  });

  it("knows that a vehicle waits between two trips", () => {
    const waiting = { ...active, routes: [{ ...route, status: "ARRIVED" as const }, second] };
    expect(openTrips([waiting])[0]).toMatchObject({ between: true, now: undefined });
  });
});

it("lists the trips that ended, without the ones that never started", () => {
  const list = {
    ...arrived,
    routes: [
      { ...route, status: "ARRIVED" as const, startedAt: "2026-12-20T10:00:00Z" },
      { ...second, status: "CANCELED" as const },
      { ...second, id: "leg3", status: "CANCELED" as const, startedAt: "2026-12-21T10:00:00Z" },
    ],
  };
  expect(doneTrips([list]).map(({ trip }) => trip.id)).toEqual(["leg3", "leg1"]);
});

it("moves a trip that waits one place, and keeps the others", () => {
  const list = { ...planned, routes: [{ ...route, id: "now", status: "ACTIVE" as const }, route, second] };
  const step = { list, trip: second };
  expect(moved(step, -1)!.map(({ tripRouteId }) => tripRouteId)).toEqual(["leg2", "leg1"]);
  expect(moved(step, 1)).toBeNull();
});
