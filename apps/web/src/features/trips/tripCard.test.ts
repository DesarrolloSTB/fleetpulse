import { expect, it } from "vitest";
import { driverStep, farWarning } from "./tripCard";
import { active, arrived, planned, route, second } from "./tripFixtures";

it("gives the trip of now, and the ones that come after it", () => {
  const trip = { ...active, routes: [{ ...route, status: "CANCELED" as const }, ...active.routes] };
  expect(driverStep(trip)).toEqual({ route: active.routes[0], after: [second], action: "arrive" });
  expect(driverStep({ ...trip, routes: [...arrived.routes, second] })).toEqual({ route: second, after: [], action: "start" });
  expect(driverStep(planned)).toEqual({ route, after: [], action: "start" });
  expect(driverStep(arrived)).toBeUndefined();
});

it("warns when the vehicle is far from the start, or from the destination of the trip of now", () => {
  const current = active.routes[0]!;
  expect(farWarning(current, null)).toBeNull();
  expect(farWarning(current, [route.destination.lat, route.destination.lon])).toBeNull();
  expect(farWarning(current, [route.origin.lat, route.origin.lon])).toContain("from the destination");
  expect(farWarning(route, [route.origin.lat, route.origin.lon])).toBeNull();
  expect(farWarning(route, [route.origin.lat - 0.1, route.origin.lon])).toBe("The vehicle is about 11.1 km from the start, in a straight line");
});
