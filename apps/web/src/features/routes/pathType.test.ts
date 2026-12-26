import { expect, it } from "vitest";
import { canUse, fallbackWarning, pathTypeOf } from "./pathType";

it("gives a truck its own path, and the others go anywhere", () => {
  expect(pathTypeOf({ type: "TRUCK" })).toBe("TRUCK");
  expect(pathTypeOf({ type: "PICKUP" })).toBe("CAR");
  expect(canUse("TRUCK", { calculationType: "CAR" })).toBe(false);
  expect(canUse("TRUCK", { calculationType: "TRUCK" })).toBe(true);
  expect(canUse("CAR", { calculationType: "TRUCK" })).toBe(true);
});

it("warns when the path is not the one that was asked", () => {
  expect(fallbackWarning("TRUCK", "TRUCK")).toBeNull();
  expect(fallbackWarning("TRUCK", "CAR")).toContain("Check it before a truck uses it.");
  expect(fallbackWarning("CAR", "STRAIGHT_LINE")).toContain("only a straight line");
});
