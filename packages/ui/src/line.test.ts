import { expect, it } from "vitest";
import { cutAt, distanceMeters, type Line } from "./line";

const line: Line = [[0, 0], [0, 1], [0, 2], [0, 3]];

it("measures the distance between two places", () => {
  expect(distanceMeters([0, 0], { lat: 0, lon: 1 })).toBeCloseTo(111_195, -1);
});

it("cuts the line where the vehicle is, also when it is beside the road", () => {
  expect(cutAt(line, [0.05, 1.9])).toEqual({ done: line.slice(0, 3), rest: line.slice(2) });
  expect(cutAt(line, [0, 9]).rest).toHaveLength(1);
});
