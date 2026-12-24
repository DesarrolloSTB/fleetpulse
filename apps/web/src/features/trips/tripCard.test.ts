import { describe, expect, it } from "vitest";
import { currentRoute, driverStep, farWarning, nextRoute, pendingInputs, repeatInputs, returnInputs } from "./tripCard";
import { active, arrived, planned, route, second } from "./tripFixtures";

describe("trip routes", () => {
  it("numbers the active or next route among the routes still counted", () => {
    const trip = { ...active, routes: [{ ...route, status: "CANCELED" as const }, ...active.routes] };
    expect(currentRoute(trip)).toBe(active.routes[0]);
    expect(nextRoute(trip)).toBe(second);
    expect(driverStep(trip)).toEqual({ route: active.routes[0], number: 1, total: 2, action: "arrive" });
    expect(driverStep({ ...trip, routes: [...arrived.routes, second] })).toMatchObject({ number: 3, total: 3, action: "start" });
    expect(driverStep(arrived)).toBeUndefined();
    expect(currentRoute(planned)).toBeUndefined();
  });

  it("copies eligible saved routes and reverses a return without changing the trip", () => {
    const trip = { ...active, routes: [...active.routes, { ...route, routeId: null }, { ...route, status: "CANCELED" as const }] };
    const firstInput = { routeId: "r1", customerId: "c1", reverse: false };
    const secondInput = { routeId: "r2", customerId: null, reverse: true };
    expect(pendingInputs(trip)).toEqual([secondInput]);
    expect(returnInputs(trip)).toEqual([{ ...secondInput, reverse: false }, { ...firstInput, reverse: true }]);
    expect(repeatInputs(trip)).toEqual([firstInput, secondInput]);
  });

  it("uses the active destination for the arrival warning", () => {
    const current = currentRoute(active)!;
    expect(farWarning(current, null)).toBeNull();
    expect(farWarning(current, [route.destination.lat, route.destination.lon])).toBeNull();
    expect(farWarning(current, [route.origin.lat, route.origin.lon])).toContain("from the destination");
    expect(farWarning(route, [route.origin.lat, route.origin.lon])).toBeNull();
    expect(farWarning(route, [route.origin.lat - 0.1, route.origin.lon])).toBe("The vehicle is about 11.1 km from the start");
  });
});
