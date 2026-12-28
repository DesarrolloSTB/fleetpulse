import { expect, it } from "vitest";
import { farWarning } from "./tripCard";
import { active, route } from "./tripFixtures";

it("warns when the vehicle is far from the start, or from the destination of the trip of now", () => {
  const current = active.routes[0]!;
  expect(farWarning(current, null)).toBeNull();
  expect(farWarning(current, [route.destination.lat, route.destination.lon])).toBeNull();
  expect(farWarning(current, [route.origin.lat, route.origin.lon])).toContain("from the destination");
  expect(farWarning(route, [route.origin.lat, route.origin.lon])).toBeNull();
  expect(farWarning(route, [route.origin.lat - 0.1, route.origin.lon])).toBe("The vehicle is about 11.1 km from the start, in a straight line");
});
